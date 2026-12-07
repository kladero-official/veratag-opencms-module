package com.kladero.veratag.opencms.model;

import java.math.BigDecimal;
import java.util.Objects;

public record JsonNumber(BigDecimal value) implements JsonValue {
    public JsonNumber {
        Objects.requireNonNull(value);
    }
}
