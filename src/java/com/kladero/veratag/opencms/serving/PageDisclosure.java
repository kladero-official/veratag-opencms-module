package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.*;
import java.util.*;

public record PageDisclosure(Optional<JsonObject> payload, List<RendererRequirement> renderers) {
    public PageDisclosure {
        Objects.requireNonNull(payload);
        renderers = List.copyOf(renderers);
    }
}
