package com.kladero.veratag.opencms.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record DisclosureContent(
        String contentId,
        String contentType,
        String contentHtmlTag,
        JsonObject contentDisplay,
        Optional<String> disclosureType,
        Optional<String> configurationRef,
        Optional<Boolean> shouldBeDisclosed,
        List<Issue> issues) {
    public DisclosureContent {
        Values.required(contentId, "contentId");
        Values.required(contentType, "contentType");
        Values.required(contentHtmlTag, "contentHtmlTag");
        Objects.requireNonNull(contentDisplay);
        Objects.requireNonNull(disclosureType);
        Objects.requireNonNull(configurationRef);
        Objects.requireNonNull(shouldBeDisclosed);
        issues = List.copyOf(issues);
    }
}
