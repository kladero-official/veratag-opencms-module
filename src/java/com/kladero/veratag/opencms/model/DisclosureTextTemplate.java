package com.kladero.veratag.opencms.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public record DisclosureTextTemplate(String name, List<Issue> issues, Map<String, String> texts) {
    public DisclosureTextTemplate {
        Objects.requireNonNull(name);
        issues = List.copyOf(issues);
        texts = Values.ordered(texts);
    }
}
