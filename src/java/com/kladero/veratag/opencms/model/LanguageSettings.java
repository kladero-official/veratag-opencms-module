package com.kladero.veratag.opencms.model;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record LanguageSettings(
        Optional<PreferredMode> preferredMode,
        Optional<String> fallbackLanguageBcp47,
        boolean hasBeenSynced) {
    public LanguageSettings {
        Objects.requireNonNull(preferredMode);
        Objects.requireNonNull(fallbackLanguageBcp47);
        if (hasBeenSynced != (preferredMode.isPresent() && fallbackLanguageBcp47.isPresent())
                || preferredMode.isPresent() != fallbackLanguageBcp47.isPresent())
            throw new ModelFailure(
                    "invalid_language", 400, "Incomplete visitor language settings.");
        fallbackLanguageBcp47.ifPresent(LanguageSettings::requireLanguage);
    }

    public static void requireLanguage(String language) {
        if (!Set.of(
                        "bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu",
                        "ga", "it", "lv", "lt", "mt", "pl", "pt", "ro", "sk", "sl", "es", "sv")
                .contains(language))
            throw new ModelFailure("invalid_language", 400, "Unsupported disclosure language.");
    }

    public static LanguageSettings initial() {
        return new LanguageSettings(Optional.empty(), Optional.empty(), false);
    }
}
