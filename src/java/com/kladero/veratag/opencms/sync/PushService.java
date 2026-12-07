package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.*;
import com.kladero.veratag.opencms.storage.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.*;

public final class PushService {
    private final Database database;
    private final SettingsRepository settings;
    private final DisclosureRepository disclosures;
    private final PushHistoryRepository history;
    private final Credentials credentials;
    private final IssueAggregator issues;
    private final RendererService renderers;
    private final ResetService reset;
    private final SynchronizationCoordinator coordinator;
    private final JsonCodec codec;
    private final Clock clock;
    private final Decoder decoder = new Decoder();

    public PushService(
            Database database,
            SettingsRepository settings,
            DisclosureRepository disclosures,
            PushHistoryRepository history,
            Credentials credentials,
            IssueAggregator issues,
            RendererService renderers,
            ResetService reset,
            SynchronizationCoordinator coordinator,
            JsonCodec codec,
            Clock clock) {
        this.database = database;
        this.settings = settings;
        this.disclosures = disclosures;
        this.history = history;
        this.credentials = credentials;
        this.issues = issues;
        this.renderers = renderers;
        this.reset = reset;
        this.coordinator = coordinator;
        this.codec = codec;
        this.clock = clock;
    }

    private static PushResult error(int status, String code, String message) {
        return new PushResult(
                status,
                Wire.obj(
                        Map.of(
                                "code",
                                Wire.str(code),
                                "message",
                                Wire.str(message),
                                "data",
                                Wire.obj(Map.of("status", Wire.num(status))))));
    }

    private static PushResult applied(
            int status, String instruction, Optional<String> ref, Optional<String> message) {
        var body = new LinkedHashMap<String, JsonValue>();
        body.put("ok", Wire.bool(message.isEmpty()));
        body.put("instruction", Wire.str(instruction));
        body.put("ref", Wire.nullable(ref));
        message.ifPresent(value -> body.put("message", Wire.str(value)));
        return new PushResult(status, Wire.obj(body));
    }

    private boolean authorized(String authorization) {
        var header =
                java.util.regex.Pattern.compile(
                                "^Bearer\\s+([A-Za-z0-9_-]+)$",
                                java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(authorization.trim());
        if (!header.matches()) return false;
        byte[] offered = header.group(1).getBytes(StandardCharsets.US_ASCII),
                secret = credentials.read(SecretName.PUSH_SECRET).orElse(new byte[0]);
        try {
            return secret.length > 0 && MessageDigest.isEqual(secret, offered);
        } finally {
            Arrays.fill(offered, (byte) 0);
            Arrays.fill(secret, (byte) 0);
        }
    }

    public PushResult receive(String authorization, byte[] body) {
        return coordinator.exclusively(
                () -> {
                    if (!database.read(settings::load).pushEnabled())
                        return error(
                                403,
                                "veratag_push_api_disabled",
                                "Push API receiving is disabled.");
                    if (!authorized(authorization))
                        return error(
                                401,
                                "veratag_push_api_unauthorized",
                                "Invalid push API credential.");
                    JsonObject payload;
                    String instruction;
                    JsonObject data;
                    try {
                        payload = Decoder.object(codec.parse(body), "push payload");
                        instruction = Decoder.text(payload, "instruction").trim();
                        data = Decoder.object(Decoder.field(payload, "data"), "data");
                    } catch (ModelFailure failure) {
                        return error(
                                400,
                                "veratag_push_api_invalid_payload",
                                "Push payload must contain string instruction and object data.");
                    }
                    if (instruction.isEmpty())
                        return error(
                                400,
                                "veratag_push_api_invalid_instruction",
                                "Push instruction is required.");
                    var ref = reference(instruction, data);
                    var now = clock.instant();
                    var success =
                            new PushHistoryEntry(now, instruction, ref, true, Optional.empty());
                    try {
                        var operation =
                                Arrays.stream(PushInstruction.values())
                                        .filter(value -> value.name().equals(instruction))
                                        .findFirst()
                                        .orElseThrow(
                                                () ->
                                                        new ModelFailure(
                                                                "veratag_push_api_unknown_instruction",
                                                                400,
                                                                "Unsupported push instruction: "
                                                                        + instruction
                                                                        + "."));
                        if (operation == PushInstruction.CHANNEL_DELETE)
                            reset.channelDeleted(success);
                        else
                            database.transaction(
                                    tx -> {
                                        var before = disclosures.snapshot(tx);
                                        apply(tx, operation, data);
                                        disclosures.collectDetached(tx, before);
                                        issues.reconcileAll(tx);
                                        settings.save(tx, settings.load(tx).withPushReceived(now));
                                        history.append(tx, success);
                                        return true;
                                    });
                    } catch (ModelFailure failure) {
                        var message = Optional.of(failure.getMessage());
                        database.transaction(
                                tx -> {
                                    settings.save(tx, settings.load(tx).withPushReceived(now));
                                    history.append(
                                            tx,
                                            new PushHistoryEntry(
                                                    now, instruction, ref, false, message));
                                    return true;
                                });
                        return applied(failure.status(), instruction, ref, message);
                    }
                    if (!instruction.equals(PushInstruction.CHANNEL_DELETE.name()))
                        renderers.reconcile();
                    return applied(200, instruction, ref, Optional.empty());
                });
    }

    private static Optional<String> reference(String instruction, JsonObject data) {
        for (String key :
                List.of(
                        "configurationRef",
                        "placementRef",
                        "textTemplateRef",
                        "contentId",
                        "channelPublicId")) {
            if (data.values().get(key) instanceof JsonString s && !s.value().isBlank())
                return Optional.of(s.value().trim());
        }
        if (instruction.equals("WEB_CONTENT_UPSERT")
                && data.values().get("content") instanceof JsonObject content
                && content.values().get("contentId") instanceof JsonString s)
            return Optional.of(s.value().trim());
        return Optional.empty();
    }

    private static String required(JsonObject data, String key) {
        if (data.values().get(key) instanceof JsonString s && !s.value().isBlank())
            return s.value().trim();
        throw new ModelFailure(
                "veratag_push_api_invalid_data", 400, "Missing required " + key + ".");
    }

    private static JsonObject requiredObject(
            JsonObject data, String key, PushInstruction operation) {
        if (data.values().get(key) instanceof JsonObject object) return object;
        throw new ModelFailure(
                "veratag_push_api_invalid_data", 400, operation.name() + " requires " + key + ".");
    }

    private void dictionaries(Connection tx, JsonObject data) throws SQLException {
        if (data.values().containsKey("configurations"))
            for (var entry :
                    Decoder.object(Decoder.field(data, "configurations"), "configurations")
                            .values()
                            .entrySet())
                disclosures.upsertConfiguration(
                        tx, entry.getKey(), decoder.configuration(entry.getValue()));
        if (data.values().containsKey("placements"))
            for (var entry :
                    Decoder.object(Decoder.field(data, "placements"), "placements")
                            .values()
                            .entrySet())
                disclosures.upsertPlacement(
                        tx, entry.getKey(), decoder.placement(entry.getValue()));
        if (data.values().containsKey("textTemplates"))
            for (var entry :
                    Decoder.object(Decoder.field(data, "textTemplates"), "textTemplates")
                            .values()
                            .entrySet())
                disclosures.upsertTextTemplate(
                        tx, entry.getKey(), decoder.template(entry.getValue()));
    }

    private void apply(Connection tx, PushInstruction operation, JsonObject data)
            throws SQLException {
        switch (operation) {
            case WEB_CONTENT_UPSERT -> {
                var page = required(data, "pageUrl");
                var contentObject = requiredObject(data, "content", operation);
                if (!(contentObject.values().get("contentId") instanceof JsonString id)
                        || id.value().isBlank())
                    throw new ModelFailure(
                            "veratag_push_api_invalid_data",
                            400,
                            "WEB_CONTENT_UPSERT contentId is required.");
                var content = decoder.content(contentObject);
                dictionaries(tx, data);
                disclosures.upsertContent(tx, page, content);
            }
            case WEB_CONTENT_DELETE -> {
                String page = required(data, "pageUrl");
                com.kladero.veratag.opencms.serving.PageAddress.storedUri(page);
                disclosures.deleteContent(tx, page, required(data, "contentId"));
            }
            case WEB_CONFIGURATION_UPSERT -> {
                var ref = required(data, "configurationRef");
                var configuration =
                        decoder.configuration(requiredObject(data, "configuration", operation));
                dictionaries(tx, data);
                disclosures.upsertConfiguration(tx, ref, configuration);
            }
            case WEB_CONFIGURATION_DELETE ->
                    disclosures.deleteConfiguration(tx, required(data, "configurationRef"));
            case WEB_PLACEMENT_UPSERT ->
                    disclosures.upsertPlacement(
                            tx,
                            required(data, "placementRef"),
                            decoder.placement(requiredObject(data, "placement", operation)));
            case WEB_PLACEMENT_DELETE ->
                    disclosures.deletePlacement(tx, required(data, "placementRef"));
            case WEB_TEXT_TEMPLATE_UPSERT ->
                    disclosures.upsertTextTemplate(
                            tx,
                            required(data, "textTemplateRef"),
                            decoder.template(requiredObject(data, "textTemplate", operation)));
            case WEB_TEXT_TEMPLATE_DELETE ->
                    disclosures.deleteTextTemplate(tx, required(data, "textTemplateRef"));
            case CHANNEL_UPSERT -> {
                var snapshot = disclosures.snapshot(tx);
                disclosures.saveChannel(
                        tx,
                        new ChannelDetails(
                                Decoder.text(data, "displayName").trim(),
                                snapshot.channelDetails().paths()),
                        decoder.channelUpdateLanguage(data, snapshot.languageSettings()));
            }
            case CHANNEL_DELETE ->
                    throw new ModelFailure(
                            "invalid_dispatch",
                            500,
                            "Channel reset requires exclusive reset transaction.");
        }
    }
}
