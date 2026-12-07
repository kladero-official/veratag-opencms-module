package com.kladero.veratag.opencms.model;

import java.util.List;

public record DisclosurePage(String pageUrl, List<DisclosureContent> content) {
    public DisclosurePage {
        Values.required(pageUrl, "pageUrl");
        com.kladero.veratag.opencms.serving.PageAddress.storedUri(pageUrl);
        content = List.copyOf(content);
    }
}
