package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.http.*;
import com.kladero.veratag.opencms.persistence.Database;
import com.kladero.veratag.opencms.persistence.SettingsRepository;
import com.kladero.veratag.opencms.storage.Credentials;
import com.kladero.veratag.opencms.storage.SecretName;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;

public final class PushConfigurationService {
    private final Database database;
    private final SettingsRepository settings;
    private final Credentials credentials;
    private final BackendClient backend;
    private final SynchronizationCoordinator coordinator;
    private final URI origin;

    public PushConfigurationService(
            Database database,
            SettingsRepository settings,
            Credentials credentials,
            BackendClient backend,
            SynchronizationCoordinator coordinator,
            URI origin) {
        this.database = database;
        this.settings = settings;
        this.credentials = credentials;
        this.backend = backend;
        this.coordinator = coordinator;
        this.origin = origin;
    }

    public URI receivingUrl() {
        return origin.resolve("/veratag/v1/push-api/receive");
    }

    public PushApiStatus status() {
        try (var key = credentials.pull()) {
            return !backend.canRequest(key) ? PushApiStatus.empty() : backend.pushStatus(key);
        }
    }

    public PushApiStatus configure() {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    try (var key = credentials.pull();
                            var secret = PushSecret.generate()) {
                        var result = backend.configurePush(key, receivingUrl(), secret);
                        byte[] bytes = secret.copy();
                        try {
                            database.transaction(
                                    tx -> {
                                        settings.saveSecret(
                                                tx,
                                                SecretName.PUSH_SECRET,
                                                credentials.encrypt(SecretName.PUSH_SECRET, bytes));
                                        settings.save(
                                                tx, settings.load(tx).withPush(result.enabled()));
                                        return result;
                                    });
                        } finally {
                            Arrays.fill(bytes, (byte) 0);
                        }
                        return result;
                    }
                });
    }

    public PushApiStatus setEnabled(boolean enabled) {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    try (var key = credentials.pull()) {
                        var result = backend.setPushEnabled(key, enabled);
                        database.transaction(
                                tx -> {
                                    settings.save(tx, settings.load(tx).withPush(result.enabled()));
                                    return result;
                                });
                        return result;
                    }
                });
    }

    public PushApiStatus remove() {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    try (var key = credentials.pull()) {
                        var result = backend.removePush(key, Duration.ofSeconds(20));
                        database.transaction(
                                tx -> {
                                    settings.deleteSecret(tx, SecretName.PUSH_SECRET);
                                    settings.save(tx, settings.load(tx).withPush(false));
                                    return result;
                                });
                        return result;
                    }
                });
    }
}
