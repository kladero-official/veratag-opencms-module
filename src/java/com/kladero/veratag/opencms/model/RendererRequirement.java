package com.kladero.veratag.opencms.model;

public record RendererRequirement(String fileName, String scriptReleaseVersion) {
    public RendererRequirement {
        if (!fileName.matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.js") || fileName.contains(".."))
            throw new ModelFailure("invalid_renderer", 400, "Invalid renderer filename.");
        Values.required(scriptReleaseVersion, "scriptReleaseVersion");
    }
}
