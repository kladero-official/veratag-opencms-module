package com.kladero.veratag.opencms.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record DisclosureConfiguration(
        String name,
        List<Issue> issues,
        List<String> placementRefs,
        Map<String, Map<String, SlotValue>> slots) {
    public DisclosureConfiguration {
        Objects.requireNonNull(name);
        issues = List.copyOf(issues);
        placementRefs = List.copyOf(placementRefs);
        var copy = new LinkedHashMap<String, Map<String, SlotValue>>();
        slots.forEach((key, value) -> copy.put(key, Values.ordered(value)));
        slots = Values.ordered(copy);
    }
}
