package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.Values;
import java.util.Map;
import java.util.Objects;

public record ResolvedDisclosureText(String language, Map<String, String> slots) {
    public ResolvedDisclosureText {
        Objects.requireNonNull(language);
        slots = Values.ordered(slots);
    }
}
