package com.kladero.veratag.opencms.model;

import java.util.Objects;

public final class ModelFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final String code;
    private final int status;

    public ModelFailure(String code, int status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public ModelFailure(String code, int status, String message, Exception cause) {
        super(message, cause);
        this.code = code;
        this.status = status;
    }

    public String code() {
        return code;
    }

    public int status() {
        return status;
    }

    @Override
    public String getMessage() {
        return Objects.requireNonNull(super.getMessage());
    }
}
