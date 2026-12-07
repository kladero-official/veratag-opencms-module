package com.kladero.veratag.opencms.model;

import java.time.Instant;
import java.util.Objects;

public record Issue(
        long id, String reason, IssueImpact impact, String message, Instant detectedAt) {
    public Issue {
        Objects.requireNonNull(reason);
        Objects.requireNonNull(impact);
        Objects.requireNonNull(message);
        Objects.requireNonNull(detectedAt);
    }
}
