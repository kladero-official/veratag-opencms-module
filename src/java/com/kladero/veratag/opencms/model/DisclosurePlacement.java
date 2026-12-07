package com.kladero.veratag.opencms.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public record DisclosurePlacement(
        String name,
        List<Issue> issues,
        PlacementSchema schema,
        RendererRequirement renderScript,
        JsonValue rawParams,
        Map<String, String> slotBindings) {
    public DisclosurePlacement {
        Objects.requireNonNull(name);
        issues = List.copyOf(issues);
        Objects.requireNonNull(schema);
        Objects.requireNonNull(renderScript);
        Objects.requireNonNull(rawParams);
        slotBindings = Values.ordered(slotBindings);
    }
}
