package com.kladero.veratag.opencms.model;

import java.util.List;

public record JsonArray(List<JsonValue> values) implements JsonValue {
    public JsonArray {
        values = List.copyOf(values);
    }
}
