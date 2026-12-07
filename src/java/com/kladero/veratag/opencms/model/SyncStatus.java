package com.kladero.veratag.opencms.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

public record SyncStatus(
        boolean success,
        int statusCode,
        StatusSource statusSource,
        String message,
        Optional<Instant> lastAttemptAt,
        Optional<Instant> lastSuccessAt,
        OptionalInt receivedCount,
        Optional<Instant> nextDueAt) {
    public SyncStatus {
        Objects.requireNonNull(statusSource);
        Objects.requireNonNull(message);
        Objects.requireNonNull(lastAttemptAt);
        Objects.requireNonNull(lastSuccessAt);
        Objects.requireNonNull(receivedCount);
        Objects.requireNonNull(nextDueAt);
    }
}
