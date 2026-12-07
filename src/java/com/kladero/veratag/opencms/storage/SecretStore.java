package com.kladero.veratag.opencms.storage;

import com.kladero.veratag.opencms.model.ModelFailure;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class SecretStore implements AutoCloseable {
    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    public SecretStore(Path path) {
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || !Files.getOwner(path, LinkOption.NOFOLLOW_LINKS)
                            .equals(
                                    path.getFileSystem()
                                            .getUserPrincipalLookupService()
                                            .lookupPrincipalByName(System.getProperty("user.name")))
                    || !Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
                            .containsAll(
                                    Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS))
                    || Files.size(path) != 32) throw failure();
            key = Files.readAllBytes(path);
            if (key.length != 32) {
                Arrays.fill(key, (byte) 0);
                throw failure();
            }
        } catch (IOException e) {
            throw new ModelFailure(
                    "secret_failure", 500, "Unable to read protected module key.", e);
        }
    }

    private static ModelFailure failure() {
        return new ModelFailure(
                "secret_failure", 500, "Module key must be an owner-only 32-byte regular file.");
    }

    private Cipher cipher(int mode, SecretName name, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(("veratag:secret:v1:" + name.name()).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    public EncryptedSecret encrypt(SecretName name, byte[] plaintext) {
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        try {
            return new EncryptedSecret(
                    nonce, cipher(Cipher.ENCRYPT_MODE, name, nonce).doFinal(plaintext));
        } catch (GeneralSecurityException e) {
            throw new ModelFailure(
                    "secret_failure", 500, "Unable to encrypt module credential.", e);
        }
    }

    public byte[] decrypt(SecretName name, EncryptedSecret secret) {
        try {
            return cipher(Cipher.DECRYPT_MODE, name, secret.nonce()).doFinal(secret.ciphertext());
        } catch (GeneralSecurityException e) {
            throw new ModelFailure(
                    "secret_failure",
                    500,
                    "Unable to decrypt saved credential; restore the original module key.",
                    e);
        }
    }

    @Override
    public void close() {
        Arrays.fill(key, (byte) 0);
    }
}
