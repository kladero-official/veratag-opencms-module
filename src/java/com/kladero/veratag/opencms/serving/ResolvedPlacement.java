package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.*;
import java.util.Objects;

public record ResolvedPlacement(
        String placementName,
        PlacementSchema schema,
        JsonValue params,
        RendererRequirement renderer) {
    public ResolvedPlacement {
        Objects.requireNonNull(placementName);
        Objects.requireNonNull(schema);
        Objects.requireNonNull(params);
        Objects.requireNonNull(renderer);
    }
}
