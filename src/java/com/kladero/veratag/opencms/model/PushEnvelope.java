package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record PushEnvelope(String instruction, JsonObject data) {
    public PushEnvelope {
        Values.required(instruction, "instruction");
        Objects.requireNonNull(data);
    }
}
