package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record ChannelDetails(String displayName, ChannelPaths paths) {
    public ChannelDetails {
        Objects.requireNonNull(displayName);
        Objects.requireNonNull(paths);
    }
}
