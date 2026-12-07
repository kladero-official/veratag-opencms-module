package com.kladero.veratag.opencms.model;

import java.util.List;

public record ChannelPaths(
        String channelDashboardPath,
        String channelDisclosureConfigurationsPath,
        String channelDisclosureTextTemplatesPath,
        String channelDisclosurePlacementsPath,
        String channelContentManagementPath,
        String channelSettingsPath) {
    public ChannelPaths {
        for (String path :
                List.of(
                        channelDashboardPath,
                        channelDisclosureConfigurationsPath,
                        channelDisclosureTextTemplatesPath,
                        channelDisclosurePlacementsPath,
                        channelContentManagementPath,
                        channelSettingsPath)) {
            if (!path.isEmpty()
                    && (!path.startsWith("/") || path.startsWith("//") || path.contains("\\")))
                throw new ModelFailure("invalid_path", 400, "Invalid channel dashboard path.");
        }
    }
}
