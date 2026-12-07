package com.kladero.veratag.opencms.storage;

public final class EncryptedSecret {
    private final byte[] nonce;
    private final byte[] ciphertext;

    public EncryptedSecret(byte[] nonce, byte[] ciphertext) {
        if (nonce.length != 12 || ciphertext.length < 16) {
            throw new IllegalArgumentException("Invalid encrypted secret envelope.");
        }
        this.nonce = nonce.clone();
        this.ciphertext = ciphertext.clone();
    }

    public byte[] nonce() {
        return nonce.clone();
    }

    public byte[] ciphertext() {
        return ciphertext.clone();
    }

    @Override
    public String toString() {
        return "EncryptedSecret[redacted]";
    }
}
