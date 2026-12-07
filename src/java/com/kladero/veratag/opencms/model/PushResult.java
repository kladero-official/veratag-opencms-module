package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record PushResult(int status, JsonObject body) {
    public PushResult {
        Objects.requireNonNull(body);
    }
}
