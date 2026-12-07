package com.kladero.veratag.opencms.http;

import com.kladero.veratag.opencms.model.StatusSource;
import java.util.Objects;
import java.util.Optional;

public final class BackendFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int statusCode;
    private final StatusSource source;
    private final transient Optional<String> backendStatus;

    public BackendFailure(
            int code, StatusSource source, String message, Optional<String> backendStatus) {
        super(message);
        statusCode = code;
        this.source = Objects.requireNonNull(source);
        this.backendStatus = Objects.requireNonNull(backendStatus);
    }

    public int statusCode() {
        return statusCode;
    }

    public StatusSource source() {
        return source;
    }

    public Optional<String> backendStatus() {
        return backendStatus;
    }

    @Override
    public String getMessage() {
        return Objects.requireNonNull(super.getMessage());
    }
}
