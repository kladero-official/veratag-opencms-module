package com.kladero.veratag.opencms.http;

import com.kladero.veratag.opencms.config.GeneratedBuildConfig;
import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

public final class BackendClient {
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private final JsonCodec codec;
    private final Decoder decoder = new Decoder();
    private final BackendTransport transport;
    private final BackendErrorDescriber errors;

    public BackendClient(JsonCodec codec, BackendTransport transport) {
        this.codec = codec;
        this.transport = transport;
        errors = new BackendErrorDescriber(codec);
    }

    public boolean canRequest(PullCredential credential) {
        return !credential.empty();
    }

    private BackendResponse request(
            PullCredential credential,
            String method,
            String endpoint,
            Optional<JsonObject> body,
            Duration timeout,
            int limit) {
        if (!canRequest(credential))
            throw new BackendFailure(
                    0,
                    StatusSource.LOCAL_PLUGIN,
                    "Missing Pull Synchronization API Key.",
                    Optional.empty());
        var headers = new LinkedHashMap<String, String>();
        headers.put("X-Cms-Plugin-Channel-Type", "channel:type:cms:opencms");
        headers.put("X-Cms-Plugin-Version", GeneratedBuildConfig.VERSION);
        headers.put("Authorization", credential.header());
        headers.put("Content-Type", "application/json");
        URI uri =
                URI.create(GeneratedBuildConfig.BACKEND_BASE_URL + "/cms-integrations/" + endpoint);
        BackendResponse response;
        try {
            response =
                    transport.execute(
                            new BackendRequest(
                                    method,
                                    uri,
                                    headers,
                                    body.map(codec::encode).orElse(new byte[0]),
                                    timeout,
                                    limit));
        } catch (TransportFailure failure) {
            throw errors.transport(failure);
        }
        if (!response.successful())
            throw errors.describe(
                    response,
                    endpoint.equals("pull-synchronization")
                            || endpoint.startsWith("render-script?"));
        return response;
    }

    private JsonValue json(BackendResponse response) {
        try {
            return codec.parse(response.body());
        } catch (ModelFailure failure) {
            throw new BackendFailure(
                    response.statusCode(),
                    StatusSource.REMOTE_BACKEND_RESPONSE,
                    "Backend response body is not valid JSON.",
                    Optional.empty());
        }
    }

    public DisclosureSnapshot pull(PullCredential credential) {
        var response =
                request(
                        credential,
                        "GET",
                        "pull-synchronization",
                        Optional.empty(),
                        TIMEOUT,
                        16 * 1024 * 1024);
        try {
            return decoder.snapshot(json(response));
        } catch (ModelFailure failure) {
            throw new BackendFailure(
                    response.statusCode(),
                    StatusSource.REMOTE_BACKEND_RESPONSE,
                    failure.getMessage(),
                    Optional.empty());
        }
    }

    public byte[] renderer(PullCredential credential, String version) {
        Values.required(version, "version");
        byte[] data =
                request(
                                credential,
                                "GET",
                                "render-script?version="
                                        + URLEncoder.encode(version, StandardCharsets.UTF_8)
                                                .replace("+", "%20"),
                                Optional.empty(),
                                TIMEOUT,
                                1024 * 1024)
                        .body();
        if (new String(data, StandardCharsets.UTF_8).isBlank())
            throw new BackendFailure(
                    200,
                    StatusSource.REMOTE_BACKEND_RESPONSE,
                    "Backend response body is empty.",
                    Optional.empty());
        return data;
    }

    private PushApiStatus push(BackendResponse response) {
        try {
            return PushApiStatus.decode(codec.parse(response.body()));
        } catch (ModelFailure failure) {
            throw new BackendFailure(
                    502,
                    StatusSource.REMOTE_BACKEND_RESPONSE,
                    "Invalid vera[tag] push status response: " + failure.getMessage(),
                    Optional.empty());
        }
    }

    public void probeCompatibility(PullCredential credential) {
        var response = request(credential, "GET", "push-api", Optional.empty(), TIMEOUT, 65536);
        var details = errors.describe(response, false);
        if (details.backendStatus()
                .filter(
                        status ->
                                status.equals("CMS_PLUGIN_UPDATE_REQUIRED")
                                        || status.equals("CMS_PLUGIN_DISABLED"))
                .isPresent()) throw details;
    }

    public PushApiStatus pushStatus(PullCredential credential) {
        return push(request(credential, "GET", "push-api", Optional.empty(), TIMEOUT, 65536));
    }

    public PushApiStatus configurePush(PullCredential credential, URI endpoint, PushSecret secret) {
        return push(
                request(
                        credential,
                        "PUT",
                        "push-api",
                        Optional.of(
                                Wire.obj(
                                        Map.of(
                                                "endpointUrl",
                                                Wire.str(endpoint.toString()),
                                                "secret",
                                                Wire.str(secret.value())))),
                        TIMEOUT,
                        65536));
    }

    public PushApiStatus setPushEnabled(PullCredential credential, boolean enabled) {
        return push(
                request(
                        credential,
                        "PATCH",
                        "push-api/enabled",
                        Optional.of(Wire.obj(Map.of("enabled", Wire.bool(enabled)))),
                        TIMEOUT,
                        65536));
    }

    public PushApiStatus removePush(PullCredential credential, Duration timeout) {
        var response = request(credential, "DELETE", "push-api", Optional.empty(), timeout, 65536);
        return new String(response.body(), StandardCharsets.UTF_8).isBlank()
                ? PushApiStatus.empty()
                : push(response);
    }

    public LanguageSettings setLanguage(
            PullCredential credential, PreferredMode mode, String fallback) {
        LanguageSettings.requireLanguage(fallback);
        return decoder.updatedLanguage(
                json(
                        request(
                                credential,
                                "PUT",
                                "visitor-disclosure-language-settings",
                                Optional.of(
                                        Wire.obj(
                                                Map.of(
                                                        "preferredMode",
                                                        Wire.str(mode.name()),
                                                        "fallbackLanguageBcp47",
                                                        Wire.str(fallback)))),
                                TIMEOUT,
                                65536)));
    }
}
