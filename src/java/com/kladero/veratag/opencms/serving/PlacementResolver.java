package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.*;
import java.util.*;

public final class PlacementResolver {
    public Optional<ResolvedPlacement> resolve(
            DisclosurePlacement placement, ResolvedDisclosureText text) {
        JsonValue params = placement.rawParams();
        for (var binding : placement.slotBindings().entrySet()) {
            String slot = text.slots().get(binding.getValue());
            if (slot == null || slot.isBlank()) return Optional.empty();
            String[] segments = binding.getKey().split("\\.", -1);
            if (Arrays.stream(segments).anyMatch(String::isBlank)) return Optional.empty();
            var updated = insert(params, segments, 0, new JsonString(slot));
            if (updated.isEmpty()) return Optional.empty();
            params = updated.orElseThrow();
        }
        return Optional.of(
                new ResolvedPlacement(
                        placement.name(), placement.schema(), params, placement.renderScript()));
    }

    private Optional<JsonValue> insert(
            JsonValue target, String[] path, int index, JsonString value) {
        if (index == path.length) return Optional.of(value);
        String key = path[index];
        if (target instanceof JsonArray array) {
            if (!key.matches("0|[1-9][0-9]{0,8}")) return Optional.empty();
            int position = Integer.parseInt(key);
            if (position > array.values().size()) return Optional.empty();
            var copy = new ArrayList<>(array.values());
            JsonValue existing =
                    position == copy.size() ? new JsonObject(Map.of()) : copy.get(position);
            var updated = insert(existing, path, index + 1, value);
            if (updated.isEmpty()) return Optional.empty();
            if (position == copy.size()) copy.add(updated.orElseThrow());
            else copy.set(position, updated.orElseThrow());
            return Optional.of(new JsonArray(copy));
        }
        var copy = new LinkedHashMap<String, JsonValue>();
        if (target instanceof JsonObject object) copy.putAll(object.values());
        var existing = copy.getOrDefault(key, new JsonObject(Map.of()));
        var updated = insert(existing, path, index + 1, value);
        if (updated.isEmpty()) return Optional.empty();
        copy.put(key, updated.orElseThrow());
        return Optional.of(new JsonObject(copy));
    }
}
