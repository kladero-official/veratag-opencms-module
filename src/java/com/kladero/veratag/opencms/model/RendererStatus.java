package com.kladero.veratag.opencms.model;

import java.time.Instant;
import java.util.*;

public record RendererStatus(
        String fileName,
        String requiredVersion,
        Optional<String> cachedVersion,
        Optional<String> sha256,
        OptionalLong byteCount,
        Optional<Instant> lastAttemptAt,
        Optional<Instant> lastSuccessAt,
        int statusCode,
        StatusSource statusSource,
        String message) {
    public RendererStatus {
        new RendererRequirement(fileName, requiredVersion);
        Objects.requireNonNull(cachedVersion);
        Objects.requireNonNull(sha256);
        Objects.requireNonNull(byteCount);
        Objects.requireNonNull(lastAttemptAt);
        Objects.requireNonNull(lastSuccessAt);
        Objects.requireNonNull(statusSource);
        Objects.requireNonNull(message);
        if (cachedVersion.isPresent() != sha256.isPresent()
                || cachedVersion.isPresent() != byteCount.isPresent())
            throw new ModelFailure("renderer_status", 500, "Incomplete renderer cache metadata.");
    }

    public static RendererStatus initial(RendererRequirement r) {
        return new RendererStatus(
                r.fileName(),
                r.scriptReleaseVersion(),
                Optional.empty(),
                Optional.empty(),
                OptionalLong.empty(),
                Optional.empty(),
                Optional.empty(),
                0,
                StatusSource.LOCAL_PLUGIN,
                "");
    }
}
