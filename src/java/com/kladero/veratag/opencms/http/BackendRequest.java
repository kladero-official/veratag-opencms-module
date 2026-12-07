package com.kladero.veratag.opencms.http;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

public final class BackendRequest {
    private final String method;
    private final URI uri;
    private final Map<String, String> headers;
    private final byte[] body;
    private final Duration timeout;
    private final int maximumBytes;

    public BackendRequest(
            String method,
            URI uri,
            Map<String, String> headers,
            byte[] body,
            Duration timeout,
            int maximumBytes) {
        this.method = Objects.requireNonNull(method);
        this.uri = Objects.requireNonNull(uri);
        this.headers = Map.copyOf(headers);
        this.body = body.clone();
        this.timeout = Objects.requireNonNull(timeout);
        if (maximumBytes < 1 || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("Invalid request limits");
        }
        this.maximumBytes = maximumBytes;
    }

    public String method() {
        return method;
    }

    public URI uri() {
        return uri;
    }

    public Map<String, String> headers() {
        return headers;
    }

    public byte[] body() {
        return body.clone();
    }

    public Duration timeout() {
        return timeout;
    }

    public int maximumBytes() {
        return maximumBytes;
    }

    @Override
    public String toString() {
        return "BackendRequest[" + method + ", redacted]";
    }
}
