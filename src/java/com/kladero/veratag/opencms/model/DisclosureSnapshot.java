package com.kladero.veratag.opencms.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public record DisclosureSnapshot(
        ChannelDetails channelDetails,
        LanguageSettings languageSettings,
        Map<String, DisclosureConfiguration> configurations,
        Map<String, DisclosurePlacement> placements,
        Map<String, DisclosureTextTemplate> textTemplates,
        List<DisclosurePage> pages) {
    public DisclosureSnapshot {
        Objects.requireNonNull(channelDetails);
        Objects.requireNonNull(languageSettings);
        configurations = Values.ordered(configurations);
        placements = Values.ordered(placements);
        textTemplates = Values.ordered(textTemplates);
        pages = List.copyOf(pages);
    }

    public int contentCount() {
        return pages.stream().mapToInt(p -> p.content().size()).sum();
    }
}
