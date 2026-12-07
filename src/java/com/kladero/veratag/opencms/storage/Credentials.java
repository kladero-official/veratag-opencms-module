package com.kladero.veratag.opencms.storage;

import com.kladero.veratag.opencms.http.PullCredential;
import com.kladero.veratag.opencms.persistence.Database;
import com.kladero.veratag.opencms.persistence.SettingsRepository;
import java.util.Arrays;
import java.util.Optional;

public final class Credentials {
    private final Database database;
    private final SettingsRepository settings;
    private final SecretStore secrets;

    public Credentials(Database database, SettingsRepository settings, SecretStore secrets) {
        this.database = database;
        this.settings = settings;
        this.secrets = secrets;
    }

    public Optional<byte[]> read(SecretName name) {
        return database.read(tx -> settings.secret(tx, name))
                .map(value -> secrets.decrypt(name, value));
    }

    public PullCredential pull() {
        byte[] bytes = read(SecretName.PULL_KEY).orElse(new byte[0]);
        try {
            return new PullCredential(bytes);
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    public EncryptedSecret encrypt(SecretName name, byte[] value) {
        return secrets.encrypt(name, value);
    }
}
