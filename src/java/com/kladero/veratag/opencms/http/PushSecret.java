package com.kladero.veratag.opencms.http;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

public final class PushSecret implements AutoCloseable {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final byte[] bytes;

    public PushSecret(byte[] value) {
        bytes = value.clone();
    }

    public static PushSecret generate() {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        try {
            return new PushSecret(Base64.getUrlEncoder().withoutPadding().encode(random));
        } finally {
            Arrays.fill(random, (byte) 0);
        }
    }

    public byte[] copy() {
        return bytes.clone();
    }

    String value() {
        return new String(bytes, StandardCharsets.US_ASCII);
    }

    @Override
    public void close() {
        Arrays.fill(bytes, (byte) 0);
    }

    @Override
    public String toString() {
        return "PushSecret[redacted]";
    }
}
