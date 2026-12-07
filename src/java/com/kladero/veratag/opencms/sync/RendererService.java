package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.http.*;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.*;
import com.kladero.veratag.opencms.storage.*;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

public final class RendererService {
    private final Database database;
    private final RendererRepository repository;
    private final SettingsRepository settings;
    private final Credentials credentials;
    private final RendererFiles files;
    private final BackendClient backend;
    private final SynchronizationCoordinator coordinator;
    private final Clock clock;

    public RendererService(
            Database database,
            RendererRepository repository,
            SettingsRepository settings,
            Credentials credentials,
            RendererFiles files,
            BackendClient backend,
            SynchronizationCoordinator coordinator,
            Clock clock) {
        this.database = database;
        this.repository = repository;
        this.settings = settings;
        this.credentials = credentials;
        this.files = files;
        this.backend = backend;
        this.coordinator = coordinator;
        this.clock = clock;
    }

    public List<RendererStatus> status() {
        return database.read(repository::status);
    }

    public List<RendererStatus> reconcile() {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    var requirements = new LinkedHashMap<String, RendererRequirement>();
                    var conflicts = new HashSet<String>();
                    for (var r : database.read(repository::required)) {
                        var old = requirements.putIfAbsent(r.fileName(), r);
                        if (old != null && !old.equals(r)) conflicts.add(r.fileName());
                    }
                    var old = new HashMap<String, RendererStatus>();
                    for (var status : status()) old.put(status.fileName(), status);
                    try (var key = credentials.pull()) {
                        for (var req : requirements.values()) {
                            var previous =
                                    old.getOrDefault(req.fileName(), RendererStatus.initial(req));
                            var now = clock.instant();
                            RendererStatus updated;
                            try {
                                if (previous.cachedVersion()
                                                .filter(req.scriptReleaseVersion()::equals)
                                                .isPresent()
                                        && files.read(
                                                        req,
                                                        previous.sha256().orElseThrow(),
                                                        previous.byteCount().orElseThrow())
                                                .isPresent())
                                    updated =
                                            new RendererStatus(
                                                    req.fileName(),
                                                    req.scriptReleaseVersion(),
                                                    previous.cachedVersion(),
                                                    previous.sha256(),
                                                    previous.byteCount(),
                                                    Optional.of(now),
                                                    previous.lastSuccessAt(),
                                                    0,
                                                    StatusSource.LOCAL_PLUGIN,
                                                    "Render script is already up to date.");
                                else {
                                    var cached =
                                            files.write(
                                                    req,
                                                    backend.renderer(
                                                            key, req.scriptReleaseVersion()));
                                    updated =
                                            new RendererStatus(
                                                    req.fileName(),
                                                    req.scriptReleaseVersion(),
                                                    Optional.of(req.scriptReleaseVersion()),
                                                    Optional.of(cached.sha256()),
                                                    OptionalLong.of(cached.size()),
                                                    Optional.of(clock.instant()),
                                                    Optional.of(clock.instant()),
                                                    200,
                                                    StatusSource.REMOTE_BACKEND_RESPONSE,
                                                    "Render script downloaded successfully.");
                                }
                            } catch (BackendFailure e) {
                                updated =
                                        failure(
                                                req,
                                                previous,
                                                clock.instant(),
                                                e.statusCode(),
                                                e.source(),
                                                e.getMessage());
                            } catch (ModelFailure e) {
                                updated =
                                        failure(
                                                req,
                                                previous,
                                                clock.instant(),
                                                e.status(),
                                                StatusSource.LOCAL_PLUGIN,
                                                e.getMessage());
                            }
                            if (conflicts.contains(req.fileName()))
                                updated =
                                        failure(
                                                req,
                                                updated,
                                                clock.instant(),
                                                409,
                                                StatusSource.LOCAL_PLUGIN,
                                                "Conflicting renderer versions required for this filename. Correct channel data. "
                                                        + updated.message());
                            RendererStatus result = updated;
                            database.transaction(
                                    tx -> {
                                        repository.saveStatus(tx, result);
                                        return result;
                                    });
                        }
                    }
                    for (String name : old.keySet())
                        if (!requirements.containsKey(name)) {
                            files.remove(name);
                            database.transaction(
                                    tx -> {
                                        repository.remove(tx, name);
                                        return name;
                                    });
                        }
                    files.reconcileFiles(requirements.keySet());
                    database.transaction(
                            tx -> {
                                var next =
                                        settings.load(tx)
                                                .withRendererDue(clock.instant().plusSeconds(2700));
                                settings.save(tx, next);
                                return next;
                            });
                    return status();
                });
    }

    private static RendererStatus failure(
            RendererRequirement r,
            RendererStatus old,
            Instant now,
            int code,
            StatusSource source,
            String message) {
        return new RendererStatus(
                r.fileName(),
                r.scriptReleaseVersion(),
                old.cachedVersion(),
                old.sha256(),
                old.byteCount(),
                Optional.of(now),
                old.lastSuccessAt(),
                code,
                source,
                message);
    }

    private Optional<CachedRenderer> read(RendererRequirement r, RendererStatus s) {
        if (s.cachedVersion().filter(r.scriptReleaseVersion()::equals).isEmpty()
                || !s.requiredVersion().equals(r.scriptReleaseVersion())) return Optional.empty();
        return files.read(r, s.sha256().orElseThrow(), s.byteCount().orElseThrow());
    }

    public Optional<CachedRenderer> cached(RendererRequirement r) {
        return coordinator.exclusively(
                () ->
                        status().stream()
                                .filter(s -> s.fileName().equals(r.fileName()))
                                .findFirst()
                                .flatMap(s -> read(r, s)));
    }

    public List<URI> urlsFor(List<RendererRequirement> requirements, URI siteOrigin) {
        var result = new ArrayList<URI>();
        var seen = new HashSet<String>();
        for (var r : requirements)
            if (seen.add(r.fileName()) && cached(r).isPresent())
                result.add(
                        siteOrigin.resolve(
                                "/veratag/v1/render-scripts/"
                                        + r.fileName()
                                        + "?v="
                                        + URLEncoder.encode(
                                                        r.scriptReleaseVersion(),
                                                        StandardCharsets.UTF_8)
                                                .replace("+", "%20")));
        return List.copyOf(result);
    }

    public void runIfDue(Instant now) {
        coordinator.exclusively(
                () -> {
                    if (database.read(settings::load)
                            .nextRendererDueAt()
                            .filter(d -> !d.isAfter(now))
                            .isPresent()) reconcile();
                    return true;
                });
    }
}
