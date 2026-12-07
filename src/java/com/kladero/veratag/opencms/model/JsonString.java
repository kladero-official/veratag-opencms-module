package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record JsonString(String value) implements JsonValue {
    public JsonString {
        Objects.requireNonNull(value);
    }
}
