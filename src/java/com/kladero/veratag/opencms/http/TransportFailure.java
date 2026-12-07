package com.kladero.veratag.opencms.http;

import java.util.Objects;

public final class TransportFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public TransportFailure(String message) {
        super(message);
    }

    public TransportFailure(String message, Exception cause) {
        super(message, cause);
    }

    @Override
    public String getMessage() {
        return Objects.requireNonNull(super.getMessage());
    }
}
