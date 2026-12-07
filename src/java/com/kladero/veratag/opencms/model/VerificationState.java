package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record VerificationState(boolean exists, String token, String url) {
    public VerificationState {
        Objects.requireNonNull(token);
        Objects.requireNonNull(url);
    }
}
