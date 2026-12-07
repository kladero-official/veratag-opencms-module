package com.kladero.veratag.opencms.http;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class PullCredential implements AutoCloseable {
    private final byte[] value;

    public PullCredential(byte[] value) {
        this.value = value.clone();
    }

    public boolean empty() {
        return value.length == 0;
    }

    String header() {
        return "Bearer " + new String(value, StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        Arrays.fill(value, (byte) 0);
    }

    @Override
    public String toString() {
        return "PullCredential[redacted]";
    }
}
