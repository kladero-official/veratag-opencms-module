package com.kladero.veratag.opencms.http;

import com.kladero.veratag.opencms.json.Decoder;
import com.kladero.veratag.opencms.model.JsonBoolean;
import com.kladero.veratag.opencms.model.JsonNull;
import com.kladero.veratag.opencms.model.JsonObject;
import com.kladero.veratag.opencms.model.JsonString;
import com.kladero.veratag.opencms.model.JsonValue;
import com.kladero.veratag.opencms.model.ModelFailure;
import java.util.Objects;
import java.util.Optional;

public record PushApiStatus(
        boolean configured,
        boolean enabled,
        Optional<String> endpointUrl,
        boolean hasCredential,
        Optional<String> secretStub,
        Optional<String> lastPushAttemptAt,
        Optional<String> lastPushAttemptStatus,
        Optional<String> lastPushAttemptStatusMessage,
        Optional<String> lastSuccessfulPushAt,
        Optional<String> lastSuccessfulPushMessage) {

    public PushApiStatus {
        Objects.requireNonNull(endpointUrl);
        Objects.requireNonNull(secretStub);
        Objects.requireNonNull(lastPushAttemptAt);
        Objects.requireNonNull(lastPushAttemptStatus);
        Objects.requireNonNull(lastPushAttemptStatusMessage);
        Objects.requireNonNull(lastSuccessfulPushAt);
        Objects.requireNonNull(lastSuccessfulPushMessage);
    }

    public static PushApiStatus empty() {
        return new PushApiStatus(
                false,
                false,
                Optional.empty(),
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    public static PushApiStatus decode(JsonValue input) {
        JsonObject object = Decoder.object(input, "push status");
        var attempt = nullableText(object, "lastPushAttemptStatus");
        if (attempt.isPresent()
                && !attempt.get().equals("SUCCESS")
                && !attempt.get().equals("FAILURE")) {
            throw invalid("lastPushAttemptStatus");
        }
        return new PushApiStatus(
                flag(object, "configured"),
                flag(object, "enabled"),
                nullableText(object, "endpointUrl"),
                flag(object, "hasCredential"),
                nullableText(object, "secretStub"),
                nullableText(object, "lastPushAttemptAt"),
                attempt,
                nullableText(object, "lastPushAttemptStatusMessage"),
                nullableText(object, "lastSuccessfulPushAt"),
                nullableText(object, "lastSuccessfulPushMessage"));
    }

    // An omitted remote registration flag is false under the push status contract.
    private static boolean flag(JsonObject object, String key) {
        if (!object.values().containsKey(key)) return false;
        if (object.values().get(key) instanceof JsonBoolean value) return value.value();
        throw invalid(key);
    }

    // Omitted, null and blank remote status strings all mean no value.
    private static Optional<String> nullableText(JsonObject object, String key) {
        if (!object.values().containsKey(key) || object.values().get(key) == JsonNull.INSTANCE) {
            return Optional.empty();
        }
        if (object.values().get(key) instanceof JsonString value) {
            return Optional.of(value.value().trim()).filter(text -> !text.isEmpty());
        }
        throw invalid(key);
    }

    private static ModelFailure invalid(String key) {
        return new ModelFailure(
                "invalid_push_status", 502, "Invalid remote push status field: " + key + ".");
    }
}
