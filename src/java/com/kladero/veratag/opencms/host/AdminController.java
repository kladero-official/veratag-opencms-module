package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.config.GeneratedBuildConfig;
import com.kladero.veratag.opencms.http.*;
import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.ContentOverviewRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.opencms.file.CmsObject;

public final class AdminController {
    private final ModuleServices services;
    private static final Map<String, Set<String>> ROUTES =
            Map.ofEntries(
                    Map.entry("settings", Set.of("GET", "POST")),
                    Map.entry("visitor-disclosure-language-settings", Set.of("PUT")),
                    Map.entry("host-setup", Set.of("POST")),
                    Map.entry("verification-file", Set.of("GET", "POST", "DELETE")),
                    Map.entry("pull-synchronization/run", Set.of("POST")),
                    Map.entry("pull-synchronization/status", Set.of("GET")),
                    Map.entry("raw-disclosures", Set.of("GET")),
                    Map.entry("content-overview", Set.of("GET")),
                    Map.entry("content-overview/page-urls", Set.of("GET")),
                    Map.entry("render-script-sync/status", Set.of("GET")),
                    Map.entry("render-script-sync/pull", Set.of("POST")),
                    Map.entry("push-api", Set.of("GET", "PUT", "DELETE")),
                    Map.entry("push-api/enabled", Set.of("PATCH")),
                    Map.entry("push-api/recent", Set.of("GET")),
                    Map.entry("unregister-from-channel", Set.of("POST")));

    public AdminController(ModuleServices services) {
        this.services = services;
    }

    public void dispatch(CmsObject cms, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentType("application/json;charset=UTF-8");
        try {
            OpenCmsContext.requireAdministrator(cms);
            AdminSession.requireToken(request, cms.getRequestContext().getCurrentUser().getName());
            var query = new LinkedHashMap<String, List<String>>();
            request.getParameterMap().forEach((key, values) -> query.put(key, List.of(values)));
            var routes = query.remove("route");
            if (routes == null || routes.size() != 1) throw invalid("route");
            String route = routes.getFirst(), method = DeliveryFilter.requestedMethod(request);
            if (!ROUTES.containsKey(route))
                throw new ModelFailure("not_found", 404, "Unknown admin route.");
            if (!ROUTES.get(route).contains(method)) {
                response.setHeader("Allow", String.join(", ", ROUTES.get(route)));
                throw new ModelFailure("method_not_allowed", 405, "Method not allowed.");
            }
            if (!Set.of("content-overview", "push-api/recent").contains(route) && !query.isEmpty())
                throw invalid("query");
            JsonObject body = Wire.obj(Map.of());
            if (Set.of("POST", "PUT", "PATCH").contains(method)) {
                String type = request.getContentType();
                if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("application/json"))
                    throw invalid("Content-Type");
                byte[] bytes = request.getInputStream().readNBytes(65537);
                if (bytes.length > 65536)
                    throw new ModelFailure(
                            "invalid_payload", 413, "Admin request body exceeds limit.");
                body = Decoder.object(services.codec().parse(bytes), "body");
            }
            JsonObject result = execute(cms, method, route, query, body);
            if (method.equals("POST")
                    && route.equals("pull-synchronization/run")
                    && !Decoder.bool(result, "ok")) response.setStatus(500);
            response.getWriter()
                    .write(
                            new String(
                                    services.codec().encode(result),
                                    java.nio.charset.StandardCharsets.UTF_8));
        } catch (ModelFailure error) {
            error(response, error.status(), error.code(), error.getMessage());
        } catch (BackendFailure error) {
            error(
                    response,
                    error.statusCode() >= 400 && error.statusCode() <= 599
                            ? error.statusCode()
                            : 502,
                    "backend_failure",
                    error.getMessage());
        }
    }

    private void error(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.getWriter()
                .write(
                        new String(
                                services.codec()
                                        .encode(
                                                Wire.obj(
                                                        Map.of(
                                                                "code",
                                                                Wire.str(code),
                                                                "message",
                                                                Wire.str(message),
                                                                "data",
                                                                Wire.obj(
                                                                        Map.of(
                                                                                "status",
                                                                                Wire.num(
                                                                                        status)))))),
                                java.nio.charset.StandardCharsets.UTF_8));
    }

    private static ModelFailure invalid(String field) {
        return new ModelFailure("invalid_payload", 400, "Invalid or missing field: " + field + ".");
    }

    private static void fields(JsonObject body, String... keys) {
        if (!Set.of(keys).containsAll(body.values().keySet())) throw invalid("body");
    }

    private static int paging(Map<String, List<String>> query, String field, int initial) {
        if (!query.containsKey(field)) return initial;
        var values = query.get(field);
        if (values == null || values.size() != 1 || !values.getFirst().matches("-?[0-9]{1,9}"))
            throw invalid(field);
        return Integer.parseInt(values.getFirst());
    }

    private JsonObject execute(
            CmsObject cms,
            String method,
            String route,
            Map<String, List<String>> query,
            JsonObject body) {
        return switch (method + " " + route) {
            case "GET settings" -> settings();
            case "POST settings" -> {
                var allowed = new ArrayList<>(List.of("apiKey"));
                Optional<Boolean> developmentMode = Optional.empty();
                fields(body, allowed.toArray(String[]::new));
                SetupService.requireReady(services);
                services.updateSettings(
                        body.values().containsKey("apiKey")
                                ? Optional.of(Decoder.text(body, "apiKey"))
                                : Optional.empty(),
                        developmentMode);
                yield settings();
            }
            case "PUT visitor-disclosure-language-settings" -> {
                fields(body, "preferredMode", "fallbackLanguageBcp47");
                String mode = Decoder.text(body, "preferredMode");
                var preferred =
                        switch (mode) {
                            case "visitor_preferred" -> PreferredMode.visitor_preferred;
                            case "server_preferred" -> PreferredMode.server_preferred;
                            default -> throw invalid("preferredMode");
                        };
                yield Wire.language(
                        services.updateLanguage(
                                preferred, Decoder.text(body, "fallbackLanguageBcp47")));
            }
            case "POST host-setup" -> {
                fields(body);
                yield SetupService.register(services, cms);
            }
            case "GET verification-file" -> verification(services.verification().state());
            case "POST verification-file" -> {
                fields(body, "verificationFileToken");
                yield verification(
                        services.verification()
                                .configure(Decoder.text(body, "verificationFileToken")));
            }
            case "DELETE verification-file" -> verification(services.verification().remove());
            case "GET pull-synchronization/status" -> pullStatus(services.pull().status());
            case "POST pull-synchronization/run" -> {
                fields(body);
                yield pullStatus(services.pull().run());
            }
            case "GET raw-disclosures" -> Wire.snapshot(services.snapshot());
            case "GET content-overview" -> services.content(new Decoder().contentQuery(query));
            case "GET content-overview/page-urls" -> services.pageUrls();
            case "GET render-script-sync/status" -> renderer(services.renderers().status());
            case "POST render-script-sync/pull" -> {
                fields(body);
                yield renderer(services.renderers().reconcile());
            }
            case "GET push-api" -> pushStatus(services.pushConfiguration().status());
            case "PUT push-api" -> {
                fields(body);
                yield pushStatus(services.pushConfiguration().configure());
            }
            case "PATCH push-api/enabled" -> {
                fields(body, "enabled");
                yield pushStatus(
                        services.pushConfiguration().setEnabled(Decoder.bool(body, "enabled")));
            }
            case "DELETE push-api" -> pushStatus(services.pushConfiguration().remove());
            case "GET push-api/recent" -> {
                if (!Set.of("pageNumber", "pageSize").containsAll(query.keySet()))
                    throw invalid("query");
                yield history(
                        services.history(
                                paging(query, "pageNumber", 1), paging(query, "pageSize", 5)));
            }
            case "POST unregister-from-channel" -> {
                fields(body);
                yield Wire.obj(
                        Map.of(
                                "ok",
                                Wire.bool(true),
                                "backendRemovalWarning",
                                Wire.nullable(services.reset().disconnect())));
            }
            default -> throw new ModelFailure("not_found", 404, "Unknown admin route.");
        };
    }

    private static JsonObject verification(VerificationState value) {
        return Wire.obj(
                Map.of(
                        "verificationFile",
                        Wire.obj(
                                Map.of(
                                        "exists",
                                        Wire.bool(value.exists()),
                                        "token",
                                        Wire.str(value.token()),
                                        "url",
                                        Wire.str(value.url())))));
    }

    private static JsonValue time(Optional<Instant> value) {
        return Wire.nullable(value.map(Instant::toString));
    }

    private static JsonValue count(OptionalInt value) {
        return value.isPresent() ? Wire.num(value.getAsInt()) : JsonNull.INSTANCE;
    }

    private static JsonObject attempt(SyncStatus value) {
        String source =
                switch (value.statusSource()) {
                    case LOCAL_PLUGIN -> "local-plugin";
                    case REMOTE_BACKEND_RESPONSE -> "remote-backend-response";
                    case REMOTE_HTTP_PROTOCOL -> "remote-http-protocol";
                };
        return Wire.obj(
                Map.of(
                        "httpResponseCode",
                        Wire.num(value.statusCode()),
                        "httpStatusText",
                        Wire.str(BackendErrorDescriber.reason(value.statusCode())),
                        "message",
                        Wire.str(value.message()),
                        "ok",
                        Wire.bool(value.success()),
                        "receivedDisclosureEntryCount",
                        count(value.receivedCount()),
                        "statusSource",
                        Wire.str(source),
                        "updated_at",
                        Wire.str(value.lastAttemptAt().map(Instant::toString).orElse(""))));
    }

    private JsonObject pullStatus(SyncStatus value) {
        return Wire.obj(
                Map.of(
                        "entryCount",
                        count(value.receivedCount()),
                        "lastPullSynchronizationStatus",
                        attempt(value),
                        "nextPullSynchronizationAt",
                        time(value.nextDueAt()),
                        "storedContentCount",
                        Wire.num(services.snapshot().contentCount()),
                        "storedContentSynchronizedAt",
                        time(value.lastSuccessAt()),
                        "batchId",
                        services.batchId()
                                .<JsonValue>map(id -> Wire.num(Long.parseLong(id)))
                                .orElse(JsonNull.INSTANCE),
                        "message",
                        Wire.str(value.message()),
                        "ok",
                        Wire.bool(value.success())));
    }

    private JsonObject settings() {
        var snapshot = services.snapshot();
        var compatibility = services.compatibility();
        String path = snapshot.channelDetails().paths().channelDashboardPath();
        var result =
                new LinkedHashMap<String, JsonValue>(
                        Map.of(
                                "apiKey",
                                Wire.str(services.apiKey()),
                                "channelDashboardUrl",
                                Wire.str(
                                        path.isEmpty()
                                                ? ""
                                                : GeneratedBuildConfig.DASHBOARD_BASE_URL
                                                        + path.substring(1)),
                                "channelDisplayName",
                                Wire.str(snapshot.channelDetails().displayName()),
                                "channelVisitorDisclosureLanguageSettings",
                                Wire.language(snapshot.languageSettings()),
                                "compatibility",
                                Wire.obj(
                                        Map.of(
                                                "status",
                                                Wire.str(compatibility.status().name()),
                                                "message",
                                                Wire.nullable(compatibility.message()))),
                                "hasConnectedSuccessfullyAtLeastOnce",
                                Wire.bool(services.connected()),
                                "hostSetup",
                                SetupService.status(services),
                                "lastPullSynchronizationStatus",
                                attempt(services.pull().status()),
                                "veratagDashboardBaseUrl",
                                Wire.str(GeneratedBuildConfig.DASHBOARD_BASE_URL)));
        return Wire.obj(result);
    }

    private static JsonObject renderer(List<RendererStatus> list) {
        boolean ok = list.stream().allMatch(AdminController::rendererOk);
        return Wire.obj(
                Map.of(
                        "ok",
                        Wire.bool(ok),
                        "message",
                        Wire.str(
                                ok
                                        ? "Render scripts are up to date."
                                        : "One or more render scripts could not be synchronized."),
                        "statuses",
                        Wire.arr(
                                list,
                                v ->
                                        Wire.obj(
                                                Map.of(
                                                        "fileName",
                                                        Wire.str(v.fileName()),
                                                        "requiredVersion",
                                                        Wire.str(v.requiredVersion()),
                                                        "cachedVersion",
                                                        Wire.nullable(v.cachedVersion()),
                                                        "lastFetchOk",
                                                        Wire.bool(rendererOk(v)),
                                                        "lastFetchErrorMessage",
                                                        rendererOk(v)
                                                                ? JsonNull.INSTANCE
                                                                : Wire.str(v.message()),
                                                        "lastFetchAt",
                                                        time(v.lastAttemptAt()))))));
    }

    private static boolean rendererOk(RendererStatus v) {
        return v.cachedVersion().filter(v.requiredVersion()::equals).isPresent()
                && (v.statusCode() == 0 || (v.statusCode() >= 200 && v.statusCode() < 300));
    }

    private JsonObject pushStatus(PushApiStatus v) {
        return Wire.obj(
                Map.ofEntries(
                        Map.entry("configured", Wire.bool(v.configured())),
                        Map.entry("enabled", Wire.bool(v.enabled())),
                        Map.entry("endpointUrl", Wire.nullable(v.endpointUrl())),
                        Map.entry("hasCredential", Wire.bool(v.hasCredential())),
                        Map.entry("secretStub", Wire.nullable(v.secretStub())),
                        Map.entry("lastPushAttemptAt", Wire.nullable(v.lastPushAttemptAt())),
                        Map.entry(
                                "lastPushAttemptStatus", Wire.nullable(v.lastPushAttemptStatus())),
                        Map.entry(
                                "lastPushAttemptStatusMessage",
                                Wire.nullable(v.lastPushAttemptStatusMessage())),
                        Map.entry("lastSuccessfulPushAt", Wire.nullable(v.lastSuccessfulPushAt())),
                        Map.entry(
                                "lastSuccessfulPushMessage",
                                Wire.nullable(v.lastSuccessfulPushMessage())),
                        Map.entry(
                                "receivingUrl",
                                Wire.str(services.pushConfiguration().receivingUrl().toString()))));
    }

    private static JsonObject history(PushHistoryPage page) {
        var rows =
                page.content().stream()
                        .<JsonValue>map(
                                row -> {
                                    var v = row.value();
                                    return Wire.obj(
                                            Map.of(
                                                    "id",
                                                    Wire.num(row.id()),
                                                    "receivedAt",
                                                    Wire.str(v.receivedAt().toString()),
                                                    "instruction",
                                                    Wire.str(v.instruction()),
                                                    "ref",
                                                    Wire.nullable(v.ref()),
                                                    "appliedSuccessfully",
                                                    Wire.bool(v.appliedSuccessfully()),
                                                    "errorMessage",
                                                    Wire.nullable(v.errorMessage())));
                                })
                        .toList();
        return ContentOverviewRepository.pagination(
                rows, page.totalElements(), page.pageNumber(), page.pageSize());
    }
}
