package com.kladero.veratag.opencms.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record PushHistoryEntry(
        Instant receivedAt,
        String instruction,
        Optional<String> ref,
        boolean appliedSuccessfully,
        Optional<String> errorMessage) {
    public PushHistoryEntry {
        Objects.requireNonNull(receivedAt);
        Values.required(instruction, "instruction");
        Objects.requireNonNull(ref);
        Objects.requireNonNull(errorMessage);
    }
}
