package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.http.BackendClient;
import com.kladero.veratag.opencms.http.BackendFailure;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.*;
import com.kladero.veratag.opencms.storage.Credentials;
import com.kladero.veratag.opencms.storage.SecretName;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

public final class PullService {
    private final Database database;
    private final SettingsRepository settings;
    private final DisclosureRepository disclosures;
    private final IssueAggregator issues;
    private final Credentials credentials;
    private final BackendClient backend;
    private final RendererService renderers;
    private final SynchronizationCoordinator coordinator;
    private final Clock clock;

    public PullService(
            Database database,
            SettingsRepository settings,
            DisclosureRepository disclosures,
            IssueAggregator issues,
            Credentials credentials,
            BackendClient backend,
            RendererService renderers,
            SynchronizationCoordinator coordinator,
            Clock clock) {
        this.database = database;
        this.settings = settings;
        this.disclosures = disclosures;
        this.issues = issues;
        this.credentials = credentials;
        this.backend = backend;
        this.renderers = renderers;
        this.coordinator = coordinator;
        this.clock = clock;
    }

    public SyncStatus status() {
        return database.read(settings::pullStatus);
    }

    public boolean saveChangedKey(String input) {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    byte[] key = input.trim().getBytes(StandardCharsets.UTF_8),
                            old = credentials.read(SecretName.PULL_KEY).orElse(new byte[0]);
                    try {
                        if (MessageDigest.isEqual(key, old)) return false;
                        database.transaction(
                                tx -> {
                                    if (key.length == 0)
                                        settings.deleteSecret(tx, SecretName.PULL_KEY);
                                    else
                                        settings.saveSecret(
                                                tx,
                                                SecretName.PULL_KEY,
                                                credentials.encrypt(SecretName.PULL_KEY, key));
                                    var previous = settings.pullStatus(tx);
                                    var initial =
                                            com.kladero.veratag.opencms.config.RuntimeSettings
                                                    .initialPull();
                                    settings.savePullStatus(
                                            tx,
                                            new SyncStatus(
                                                    false,
                                                    initial.statusCode(),
                                                    initial.statusSource(),
                                                    initial.message(),
                                                    Optional.empty(),
                                                    previous.lastSuccessAt(),
                                                    OptionalInt.empty(),
                                                    Optional.empty()),
                                            settings.latestBatchId(tx));
                                    return true;
                                });
                        return true;
                    } finally {
                        Arrays.fill(key, (byte) 0);
                        Arrays.fill(old, (byte) 0);
                    }
                });
    }

    public SyncStatus run() {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    SyncStatus previous = status(), result;
                    try (var key = credentials.pull()) {
                        var snapshot = backend.pull(key);
                        result =
                                database.transaction(
                                        tx -> {
                                            long batch =
                                                    disclosures.replaceSnapshot(
                                                            tx, snapshot, clock.instant());
                                            issues.reconcileAll(tx);
                                            settings.save(tx, settings.load(tx).withConnected());
                                            Instant finished = clock.instant();
                                            var value =
                                                    new SyncStatus(
                                                            true,
                                                            200,
                                                            StatusSource.REMOTE_BACKEND_RESPONSE,
                                                            "Pull synchronization completed successfully.",
                                                            Optional.of(finished),
                                                            Optional.of(finished),
                                                            OptionalInt.of(snapshot.contentCount()),
                                                            Optional.of(
                                                                    finished.plusSeconds(2700)));
                                            settings.savePullStatus(
                                                    tx, value, OptionalLong.of(batch));
                                            return value;
                                        });
                    } catch (BackendFailure failure) {
                        return recordFailure(
                                previous,
                                failure.statusCode(),
                                failure.source(),
                                failure.getMessage());
                    } catch (ModelFailure failure) {
                        return recordFailure(
                                previous,
                                failure.status(),
                                StatusSource.LOCAL_PLUGIN,
                                failure.getMessage());
                    }
                    renderers.reconcile();
                    return result;
                });
    }

    private SyncStatus recordFailure(
            SyncStatus previous, int code, StatusSource source, String message) {
        Instant finished = clock.instant();
        var value =
                new SyncStatus(
                        false,
                        code,
                        source,
                        message,
                        Optional.of(finished),
                        previous.lastSuccessAt(),
                        OptionalInt.empty(),
                        Optional.of(finished.plusSeconds(2700)));
        return database.transaction(
                tx -> {
                    settings.savePullStatus(tx, value, settings.latestBatchId(tx));
                    return value;
                });
    }

    public void runIfDue(Instant now) {
        coordinator.exclusively(
                () -> {
                    if (status().nextDueAt().filter(due -> !due.isAfter(now)).isPresent()) run();
                    return true;
                });
    }
}
