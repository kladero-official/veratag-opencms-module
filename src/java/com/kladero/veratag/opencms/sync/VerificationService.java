package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.model.ModelFailure;
import com.kladero.veratag.opencms.model.VerificationState;
import com.kladero.veratag.opencms.persistence.Database;
import com.kladero.veratag.opencms.persistence.SettingsRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class VerificationService {
    private static final String PREFIX = "/.well-known/veratag-verify-";
    private final Database database;
    private final SettingsRepository settings;
    private final URI origin;

    public VerificationService(Database database, SettingsRepository settings, URI origin) {
        this.database = database;
        this.settings = settings;
        this.origin = origin;
    }

    private static String path(String token) {
        return PREFIX + token + ".txt";
    }

    private VerificationState state(Optional<String> token) {
        return token.map(
                        value ->
                                new VerificationState(
                                        true, value, origin.resolve(path(value)).toString()))
                .orElse(new VerificationState(false, "", ""));
    }

    public VerificationState state() {
        return database.read(tx -> state(settings.load(tx).verificationToken()));
    }

    public VerificationState configure(String input) {
        String token = input.trim();
        if (token.isEmpty())
            throw new ModelFailure(
                    "veratag_settings_invalid_verification_file_token",
                    400,
                    "verificationFileToken must not be empty.");
        if (!token.matches("[A-Za-z0-9_-]+"))
            throw new ModelFailure(
                    "veratag_settings_invalid_verification_file_token_format",
                    400,
                    "verificationFileToken may only contain letters, numbers, underscores, and dashes.");
        return database.transaction(
                tx -> {
                    var previous = settings.load(tx);
                    previous.requireResetComplete();
                    if (previous.verificationToken()
                            .filter(value -> !value.equals(token))
                            .isPresent())
                        throw new ModelFailure(
                                "veratag_settings_verification_file_already_exists",
                                409,
                                "An existing verification file must be removed before configuring a new one.");
                    settings.save(tx, previous.withVerification(Optional.of(token)));
                    return state(Optional.of(token));
                });
    }

    public VerificationState remove() {
        return database.transaction(
                tx -> {
                    var previous = settings.load(tx);
                    previous.requireResetComplete();
                    settings.save(tx, previous.withVerification(Optional.empty()));
                    return state(Optional.empty());
                });
    }

    public Optional<byte[]> serve(String requestPath) {
        var runtime = database.read(settings::load);
        if (runtime.resetInProgress()) return Optional.empty();
        return runtime.verificationToken()
                .filter(token -> path(token).equals(requestPath))
                .map(token -> token.getBytes(StandardCharsets.UTF_8));
    }
}
