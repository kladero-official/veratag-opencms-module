package com.kladero.veratag.opencms.http;

public final class BackendResponse {
    private final int statusCode;
    private final byte[] body;

    public BackendResponse(int statusCode, byte[] body) {
        if (statusCode < 100 || statusCode > 599) {
            throw new IllegalArgumentException("Invalid HTTP status");
        }
        this.statusCode = statusCode;
        this.body = body.clone();
    }

    public int statusCode() {
        return statusCode;
    }

    public byte[] body() {
        return body.clone();
    }

    public boolean successful() {
        return statusCode >= 200 && statusCode < 300;
    }

    @Override
    public String toString() {
        return "BackendResponse[status=" + statusCode + "]";
    }
}
