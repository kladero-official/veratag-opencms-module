package com.kladero.veratag.opencms.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class Values {
    private Values() {}

    public static String required(String value, String field) {
        if (value.isBlank())
            throw new ModelFailure("invalid_value", 400, field + " must not be blank.");
        return value;
    }

    public static <T> Map<String, T> ordered(Map<String, T> value) {
        var copy = new LinkedHashMap<String, T>();
        value.forEach((k, v) -> copy.put(Objects.requireNonNull(k), Objects.requireNonNull(v)));
        return Collections.unmodifiableMap(copy);
    }
}
