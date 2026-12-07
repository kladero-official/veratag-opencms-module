package com.kladero.veratag.opencms.model;

import java.util.Objects;
import java.util.Optional;

public record SettingsChange(Optional<String> apiKey) {
    public SettingsChange {
        Objects.requireNonNull(apiKey);
        apiKey = apiKey.map(String::trim);
    }
}
