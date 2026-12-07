package com.kladero.veratag.opencms.http;

import java.util.Optional;

public final class CompatibilityService {
    private final BackendClient backend;

    public CompatibilityService(BackendClient backend) {
        this.backend = backend;
    }

    public CompatibilityStatus check(Optional<PullCredential> credential) {
        if (credential.isEmpty() || !backend.canRequest(credential.get()))
            return CompatibilityStatus.ok();
        try {
            backend.probeCompatibility(credential.get());
            return CompatibilityStatus.ok();
        } catch (BackendFailure failure) {
            return switch (failure.backendStatus().orElse("")) {
                case "CMS_PLUGIN_UPDATE_REQUIRED" ->
                        new CompatibilityStatus(
                                CompatibilityStatus.State.update_required,
                                Optional.of(failure.getMessage()));
                case "CMS_PLUGIN_DISABLED" ->
                        new CompatibilityStatus(
                                CompatibilityStatus.State.disabled,
                                Optional.of(failure.getMessage()));
                default -> CompatibilityStatus.ok();
            };
        }
    }
}
