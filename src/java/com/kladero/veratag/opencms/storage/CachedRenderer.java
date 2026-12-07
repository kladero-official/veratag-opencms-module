package com.kladero.veratag.opencms.storage;

import com.kladero.veratag.opencms.model.RendererRequirement;
import java.util.Objects;

public final class CachedRenderer {
    private final RendererRequirement requirement;
    private final String sha256;
    private final byte[] content;

    public CachedRenderer(RendererRequirement requirement, String sha256, byte[] content) {
        this.requirement = Objects.requireNonNull(requirement);
        if (!sha256.matches("[a-f0-9]{64}")) {
            throw new IllegalArgumentException("Invalid renderer digest");
        }
        this.sha256 = sha256;
        this.content = content.clone();
    }

    public RendererRequirement requirement() {
        return requirement;
    }

    public String sha256() {
        return sha256;
    }

    public byte[] content() {
        return content.clone();
    }

    public long size() {
        return content.length;
    }
}
