package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.config.GeneratedBuildConfig;
import com.kladero.veratag.opencms.http.*;
import com.kladero.veratag.opencms.json.JsonCodec;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.*;
import com.kladero.veratag.opencms.serving.*;
import com.kladero.veratag.opencms.storage.*;
import com.kladero.veratag.opencms.sync.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;

public final class ModuleServices implements AutoCloseable {
    private final Database database;
    private final SecretStore secrets;
    private final Clock clock = Clock.systemUTC();
    private final JsonCodec codec = new JsonCodec();
    private final SettingsRepository settings = new SettingsRepository(codec);
    private final DisclosureRepository disclosures = new DisclosureRepository(codec);
    private final PushHistoryRepository history = new PushHistoryRepository();
    private final SynchronizationCoordinator coordinator = new SynchronizationCoordinator();
    private final Credentials credentials;
    private final BackendClient backend;
    private final PullService pull;
    private final RendererService renderers;
    private final ResetService reset;
    private final PushService push;
    private final PushConfigurationService pushConfiguration;
    private final VerificationService verification;
    private final URI site;
    private final HostConfiguration host;
    private final HtmlDelivery html = new HtmlDelivery(codec);
    private final DisclosureAssembler assembler = new DisclosureAssembler();
    private final ContentOverviewRepository overview = new ContentOverviewRepository(codec);

    public ModuleServices(HostConfiguration host, SecretStore secrets) {
        this.host = host;
        this.secrets = secrets;
        this.site = host.site();
        Path data = host.dataDirectory();
        var files = new RendererFiles(data);
        database = new Database(data);
        boolean initialized = false;
        try {
            new MigrationRunner(database).migrate();
            credentials = new Credentials(database, settings, secrets);
            verifyKeySentinel(secrets, true);
            BackendTransport transport =
                    new NetworkTransport(URI.create(GeneratedBuildConfig.BACKEND_BASE_URL));
            backend = new BackendClient(codec, transport);
            var rendererRepository = new RendererRepository(disclosures);
            var issues = new IssueAggregator(disclosures);
            renderers =
                    new RendererService(
                            database,
                            rendererRepository,
                            settings,
                            credentials,
                            files,
                            backend,
                            coordinator,
                            clock);
            pull =
                    new PullService(
                            database,
                            settings,
                            disclosures,
                            issues,
                            credentials,
                            backend,
                            renderers,
                            coordinator,
                            clock);
            reset =
                    new ResetService(
                            database,
                            settings,
                            disclosures,
                            rendererRepository,
                            history,
                            files,
                            credentials,
                            backend,
                            coordinator,
                            clock);
            push =
                    new PushService(
                            database,
                            settings,
                            disclosures,
                            history,
                            credentials,
                            issues,
                            renderers,
                            reset,
                            coordinator,
                            codec,
                            clock);
            pushConfiguration =
                    new PushConfigurationService(
                            database, settings, credentials, backend, coordinator, site);
            verification = new VerificationService(database, settings, site);
            reset.recover();
            initialized = true;
        } finally {
            if (!initialized) database.close();
        }
    }

    public void updateSettings(Optional<String> key, Optional<Boolean> developmentMode) {
        coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    boolean changed = key.map(pull::saveChangedKey).orElse(false);
                    if (changed) pull.run();
                    return true;
                });
    }

    public HostConfiguration host() {
        return host;
    }

    public void verifyKeySentinel(SecretStore candidate, boolean initialize) {
        database.transaction(
                tx -> {
                    byte[] expected = "veratag-key-check-v1".getBytes(StandardCharsets.UTF_8);
                    var stored = settings.secret(tx, SecretName.HOST_KEY_SENTINEL);
                    if (stored.isEmpty()) {
                        if (!initialize)
                            throw new ModelFailure(
                                    "secret_failure", 500, "Encryption key sentinel is missing.");
                        // A database created before the sentinel may already hold credentials.
                        // Validate them before binding the key.
                        for (var name :
                                java.util.List.of(SecretName.PULL_KEY, SecretName.PUSH_SECRET)) {
                            var existing = settings.secret(tx, name);
                            if (existing.isPresent()) {
                                byte[] plaintext = candidate.decrypt(name, existing.orElseThrow());
                                Arrays.fill(plaintext, (byte) 0);
                            }
                        }
                        settings.saveSecret(
                                tx,
                                SecretName.HOST_KEY_SENTINEL,
                                candidate.encrypt(SecretName.HOST_KEY_SENTINEL, expected));
                    } else {
                        byte[] plaintext =
                                candidate.decrypt(
                                        SecretName.HOST_KEY_SENTINEL, stored.orElseThrow());
                        try {
                            if (!java.security.MessageDigest.isEqual(expected, plaintext))
                                throw new ModelFailure(
                                        "secret_failure",
                                        500,
                                        "Encryption key sentinel is invalid.");
                        } finally {
                            Arrays.fill(plaintext, (byte) 0);
                        }
                    }
                    return true;
                });
    }

    public void verifySchema() {
        if (new MigrationRunner(database).schemaVersion() != 1)
            throw new ModelFailure("host_setup", 503, "Module database schema is not ready.");
    }

    public URI site() {
        return site;
    }

    public JsonCodec codec() {
        return codec;
    }

    public PullService pull() {
        return pull;
    }

    public RendererService renderers() {
        return renderers;
    }

    public ResetService reset() {
        return reset;
    }

    public PushService push() {
        return push;
    }

    public PushConfigurationService pushConfiguration() {
        return pushConfiguration;
    }

    public VerificationService verification() {
        return verification;
    }

    public DisclosureSnapshot snapshot() {
        return database.read(disclosures::snapshot);
    }

    public boolean hasPage(PageAddress address) {
        return snapshot().pages().stream()
                .anyMatch(page -> address.matches(PageAddress.storedUri(page.pageUrl())));
    }

    public boolean connected() {
        return database.read(settings::load).hasConnectedSuccessfullyAtLeastOnce();
    }

    public String apiKey() {
        byte[] key = credentials.read(SecretName.PULL_KEY).orElse(new byte[0]);
        try {
            return new String(key, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public CompatibilityStatus compatibility() {
        try (var key = credentials.pull()) {
            return new CompatibilityService(backend).check(Optional.of(key));
        }
    }

    public Optional<String> batchId() {
        var id = database.read(settings::latestBatchId);
        return id.isPresent() ? Optional.of(Long.toString(id.getAsLong())) : Optional.empty();
    }

    public LanguageSettings updateLanguage(PreferredMode mode, String fallback) {
        return coordinator.exclusively(
                () -> {
                    database.read(settings::load).requireResetComplete();
                    try (var key = credentials.pull()) {
                        var language = backend.setLanguage(key, mode, fallback);
                        database.transaction(
                                tx -> {
                                    disclosures.saveChannel(
                                            tx,
                                            disclosures.snapshot(tx).channelDetails(),
                                            language);
                                    return language;
                                });
                        return language;
                    }
                });
    }

    public JsonObject content(ContentQuery query) {
        return database.read(tx -> overview.page(tx, query));
    }

    public JsonObject pageUrls() {
        return database.read(overview::pageUrls);
    }

    public PushHistoryPage history(int page, int size) {
        return database.read(tx -> history.page(tx, page, size));
    }

    public byte[] deliver(
            byte[] document,
            java.nio.charset.Charset charset,
            PageAddress address,
            String acceptLanguage,
            Optional<String> locale) {
        return coordinator.exclusively(
                () -> {
                    var disclosure =
                            database.read(
                                    tx ->
                                            settings.load(tx).resetInProgress()
                                                    ? new PageDisclosure(
                                                            Optional.empty(), java.util.List.of())
                                                    : assembler.assemble(
                                                            disclosures.snapshot(tx),
                                                            address,
                                                            acceptLanguage,
                                                            locale));
                    return html.inject(
                            document,
                            charset,
                            disclosure,
                            renderers.urlsFor(disclosure.renderers(), site));
                });
    }

    public void tick() {
        coordinator.exclusively(
                () -> {
                    var now = clock.instant();
                    pull.runIfDue(now);
                    renderers.runIfDue(now);
                    return true;
                });
    }

    @Override
    public void close() {
        coordinator.exclusively(
                () -> {
                    try {
                        database.close();
                    } finally {
                        secrets.close();
                    }
                    return true;
                });
    }
}
