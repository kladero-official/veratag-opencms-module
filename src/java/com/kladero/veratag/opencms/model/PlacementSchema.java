package com.kladero.veratag.opencms.model;

public record PlacementSchema(String schemaName, String schemaVersion) {
    public PlacementSchema {
        Values.required(schemaName, "schemaName");
        Values.required(schemaVersion, "schemaVersion");
    }
}
