package com.kladero.veratag.opencms.config;

import com.kladero.veratag.opencms.model.ModelFailure;
import com.kladero.veratag.opencms.model.StatusSource;
import com.kladero.veratag.opencms.model.SyncStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

public record RuntimeSettings(
        boolean hasConnectedSuccessfullyAtLeastOnce,
        boolean pushEnabled,
        Optional<String> verificationToken,
        boolean resetInProgress,
        Optional<Instant> lastPushReceivedAt,
        Optional<Instant> nextRendererDueAt) {
    public RuntimeSettings {
        Objects.requireNonNull(verificationToken);
        Objects.requireNonNull(lastPushReceivedAt);
        Objects.requireNonNull(nextRendererDueAt);
    }

    public static RuntimeSettings initial() {
        return new RuntimeSettings(
                false, false, Optional.empty(), false, Optional.empty(), Optional.empty());
    }

    public void requireResetComplete() {
        if (resetInProgress)
            throw new ModelFailure("reset_pending", 409, "Complete the pending local reset first.");
    }

    public RuntimeSettings withVerification(Optional<String> token) {
        return new RuntimeSettings(
                hasConnectedSuccessfullyAtLeastOnce,
                pushEnabled,
                token,
                resetInProgress,
                lastPushReceivedAt,
                nextRendererDueAt);
    }

    public RuntimeSettings withConnected() {
        return new RuntimeSettings(
                true,
                pushEnabled,
                verificationToken,
                resetInProgress,
                lastPushReceivedAt,
                nextRendererDueAt);
    }

    public RuntimeSettings withPush(boolean enabled) {
        return new RuntimeSettings(
                hasConnectedSuccessfullyAtLeastOnce,
                enabled,
                verificationToken,
                resetInProgress,
                lastPushReceivedAt,
                nextRendererDueAt);
    }

    public RuntimeSettings withReset(boolean reset) {
        return new RuntimeSettings(
                hasConnectedSuccessfullyAtLeastOnce,
                pushEnabled,
                verificationToken,
                reset,
                lastPushReceivedAt,
                nextRendererDueAt);
    }

    public RuntimeSettings withPushReceived(Instant now) {
        return new RuntimeSettings(
                hasConnectedSuccessfullyAtLeastOnce,
                pushEnabled,
                verificationToken,
                resetInProgress,
                Optional.of(now),
                nextRendererDueAt);
    }

    public RuntimeSettings withRendererDue(Instant time) {
        return new RuntimeSettings(
                hasConnectedSuccessfullyAtLeastOnce,
                pushEnabled,
                verificationToken,
                resetInProgress,
                lastPushReceivedAt,
                Optional.of(time));
    }

    public static SyncStatus initialPull() {
        return new SyncStatus(
                false,
                0,
                StatusSource.LOCAL_PLUGIN,
                "",
                Optional.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                Optional.empty());
    }
}
