package com.kladero.veratag.opencms.http;

import com.kladero.veratag.opencms.json.JsonCodec;
import com.kladero.veratag.opencms.model.*;
import java.util.Map;
import java.util.Optional;

public final class BackendErrorDescriber {
    private static final Map<Integer, String> PHRASES =
            Map.ofEntries(
                    Map.entry(200, "OK"),
                    Map.entry(400, "Bad Request"),
                    Map.entry(401, "Unauthorized"),
                    Map.entry(403, "Forbidden"),
                    Map.entry(404, "Not Found"),
                    Map.entry(409, "Conflict"),
                    Map.entry(426, "Upgrade Required"),
                    Map.entry(429, "Too Many Requests"),
                    Map.entry(500, "Internal Server Error"),
                    Map.entry(502, "Bad Gateway"),
                    Map.entry(503, "Service Unavailable"),
                    Map.entry(504, "Gateway Timeout"));
    private final JsonCodec codec;

    public BackendErrorDescriber(JsonCodec codec) {
        this.codec = codec;
    }

    public static String reason(int code) {
        return PHRASES.getOrDefault(code, "");
    }

    public BackendFailure describe(BackendResponse response, boolean synchronization) {
        Optional<String> message = Optional.empty(), status = Optional.empty();
        try {
            if (codec.parse(response.body()) instanceof JsonObject object) {
                message = text(object, "message");
                status = text(object, "status");
            }
        } catch (ModelFailure failure) {
            if (!failure.code().equals("invalid_json")) throw failure;
        }
        String label = (response.statusCode() + " " + reason(response.statusCode())).trim();
        String detail = message.orElseGet(() -> excerpt(response.body()));
        if (synchronization)
            detail =
                    "("
                            + label
                            + ") - "
                            + (detail.isEmpty()
                                    ? "Request failed with no further details."
                                    : detail);
        else if (message.isEmpty())
            detail =
                    switch (status.orElse("")) {
                        case "CMS_PLUGIN_UPDATE_REQUIRED" ->
                                "This module version is no longer supported. Please update.";
                        case "CMS_PLUGIN_DISABLED" ->
                                "This integration is currently disabled on the vera[tag] platform.";
                        default -> "Backend request failed (" + label + ").";
                    };
        return new BackendFailure(
                response.statusCode(), StatusSource.REMOTE_HTTP_PROTOCOL, detail, status);
    }

    private static String excerpt(byte[] body) {
        String value =
                new String(body, java.nio.charset.StandardCharsets.UTF_8)
                        .replaceAll("<[^>]*>", "")
                        .replaceAll("[\\p{Cntrl}]", " ")
                        .trim();
        return value.substring(0, Math.min(value.length(), 200));
    }

    private static Optional<String> text(JsonObject object, String field) {
        return object.values().get(field) instanceof JsonString s
                ? Optional.of(s.value().replaceAll("[\\p{Cntrl}]", " ").trim())
                        .filter(v -> !v.isEmpty())
                        .map(v -> v.substring(0, Math.min(v.length(), 2048)))
                : Optional.empty();
    }

    public BackendFailure transport(TransportFailure failure) {
        return new BackendFailure(
                0, StatusSource.REMOTE_HTTP_PROTOCOL, failure.getMessage(), Optional.empty());
    }
}
