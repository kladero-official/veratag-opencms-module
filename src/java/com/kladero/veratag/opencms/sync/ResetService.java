package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.config.RuntimeSettings;
import com.kladero.veratag.opencms.http.BackendClient;
import com.kladero.veratag.opencms.http.BackendFailure;
import com.kladero.veratag.opencms.model.PushHistoryEntry;
import com.kladero.veratag.opencms.model.SyncStatus;
import com.kladero.veratag.opencms.persistence.*;
import com.kladero.veratag.opencms.storage.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

public final class ResetService {
    private final Database database;
    private final SettingsRepository settings;
    private final DisclosureRepository disclosures;
    private final RendererRepository rendererRepository;
    private final PushHistoryRepository history;
    private final RendererFiles rendererFiles;
    private final Credentials credentials;
    private final BackendClient backend;
    private final SynchronizationCoordinator coordinator;
    private final Clock clock;

    public ResetService(
            Database database,
            SettingsRepository settings,
            DisclosureRepository disclosures,
            RendererRepository rendererRepository,
            PushHistoryRepository history,
            RendererFiles rendererFiles,
            Credentials credentials,
            BackendClient backend,
            SynchronizationCoordinator coordinator,
            Clock clock) {
        this.database = database;
        this.settings = settings;
        this.disclosures = disclosures;
        this.rendererRepository = rendererRepository;
        this.history = history;
        this.rendererFiles = rendererFiles;
        this.credentials = credentials;
        this.backend = backend;
        this.coordinator = coordinator;
        this.clock = clock;
    }

    public Optional<String> disconnect() {
        return coordinator.exclusively(
                () -> {
                    Optional<String> warning = Optional.empty();
                    try (var key = credentials.pull()) {
                        if (!key.empty())
                            try {
                                backend.removePush(key, Duration.ofSeconds(3));
                            } catch (BackendFailure failure) {
                                warning = Optional.of(failure.getMessage());
                            }
                    }
                    clear(Optional.empty());
                    return warning;
                });
    }

    public void channelDeleted(PushHistoryEntry entry) {
        clear(Optional.of(entry));
    }

    public void recover() {
        coordinator.exclusively(
                () -> {
                    if (database.read(settings::load).resetInProgress()) clear(Optional.empty());
                    return true;
                });
    }

    private void clear(Optional<PushHistoryEntry> entry) {
        coordinator.exclusively(
                () -> {
                    database.transaction(
                            tx -> {
                                settings.save(
                                        tx, settings.load(tx).withReset(true).withPush(false));
                                return true;
                            });
                    rendererFiles.clear();
                    database.transaction(
                            tx -> {
                                disclosures.clear(tx);
                                rendererRepository.clear(tx);
                                history.clear(tx);
                                settings.clear(tx);
                                Instant due = clock.instant().plusSeconds(2700);
                                var runtime = RuntimeSettings.initial().withRendererDue(due);
                                if (entry.isPresent()) {
                                    var received = entry.orElseThrow();
                                    runtime = runtime.withPushReceived(received.receivedAt());
                                    history.append(tx, received);
                                }
                                settings.save(tx, runtime);
                                var initial = RuntimeSettings.initialPull();
                                settings.savePullStatus(
                                        tx,
                                        new SyncStatus(
                                                false,
                                                initial.statusCode(),
                                                initial.statusSource(),
                                                initial.message(),
                                                Optional.empty(),
                                                Optional.empty(),
                                                OptionalInt.empty(),
                                                Optional.of(due)),
                                        OptionalLong.empty());
                                return true;
                            });
                    return true;
                });
    }
}
