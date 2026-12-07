package com.kladero.veratag.opencms.http;

import java.util.Objects;
import java.util.Optional;

public record CompatibilityStatus(State status, Optional<String> message) {
    public enum State {
        ok,
        update_required,
        disabled
    }

    public CompatibilityStatus {
        Objects.requireNonNull(status);
        Objects.requireNonNull(message);
    }

    public static CompatibilityStatus ok() {
        return new CompatibilityStatus(State.ok, Optional.empty());
    }
}
