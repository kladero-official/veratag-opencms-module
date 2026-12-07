package com.kladero.veratag.opencms.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public record JsonObject(Map<String, JsonValue> values) implements JsonValue {
    public JsonObject {
        var copy = new LinkedHashMap<String, JsonValue>();
        values.forEach(
                (key, value) ->
                        copy.put(Objects.requireNonNull(key), Objects.requireNonNull(value)));
        values = Collections.unmodifiableMap(copy);
    }
}
