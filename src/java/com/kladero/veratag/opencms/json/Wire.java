package com.kladero.veratag.opencms.json;

import com.kladero.veratag.opencms.model.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;

public final class Wire {
    private Wire() {}

    public static JsonString str(String value) {
        return new JsonString(value);
    }

    public static JsonValue nullable(Optional<String> value) {
        return value.<JsonValue>map(Wire::str).orElse(JsonNull.INSTANCE);
    }

    public static JsonValue nullableBool(Optional<Boolean> value) {
        return value.<JsonValue>map(Wire::bool).orElse(JsonNull.INSTANCE);
    }

    public static JsonNumber num(long value) {
        return new JsonNumber(BigDecimal.valueOf(value));
    }

    public static JsonBoolean bool(boolean value) {
        return new JsonBoolean(value);
    }

    public static JsonObject obj(Map<String, JsonValue> values) {
        return new JsonObject(values);
    }

    public static <T> JsonArray arr(List<T> values, Function<T, JsonValue> encoder) {
        return new JsonArray(values.stream().map(encoder).toList());
    }

    public static <T> JsonObject map(Map<String, T> values, Function<T, JsonValue> encoder) {
        var result = new LinkedHashMap<String, JsonValue>();
        values.forEach((key, value) -> result.put(key, encoder.apply(value)));
        return obj(result);
    }

    public static JsonObject paths(ChannelPaths p) {
        return obj(
                Map.of(
                        "channelDashboardPath",
                        str(p.channelDashboardPath()),
                        "channelDisclosureConfigurationsPath",
                        str(p.channelDisclosureConfigurationsPath()),
                        "channelDisclosureTextTemplatesPath",
                        str(p.channelDisclosureTextTemplatesPath()),
                        "channelDisclosurePlacementsPath",
                        str(p.channelDisclosurePlacementsPath()),
                        "channelContentManagementPath",
                        str(p.channelContentManagementPath()),
                        "channelSettingsPath",
                        str(p.channelSettingsPath())));
    }

    public static JsonObject language(LanguageSettings v) {
        return obj(
                Map.of(
                        "preferredMode",
                        str(v.preferredMode().map(Enum::name).orElse("")),
                        "fallbackLanguageBcp47",
                        str(v.fallbackLanguageBcp47().orElse("")),
                        "hasBeenSynced",
                        bool(v.hasBeenSynced())));
    }

    public static JsonObject issue(Issue i) {
        return obj(
                Map.of(
                        "id",
                        num(i.id()),
                        "reason",
                        str(i.reason()),
                        "impact",
                        str(i.impact().name()),
                        "message",
                        str(i.message()),
                        "detectedAt",
                        str(i.detectedAt().toString())));
    }

    public static JsonArray issues(List<Issue> list) {
        return arr(list, Wire::issue);
    }

    public static JsonObject content(DisclosureContent c) {
        return obj(
                Map.of(
                        "contentId",
                        str(c.contentId()),
                        "contentType",
                        str(c.contentType()),
                        "contentHtmlTag",
                        str(c.contentHtmlTag()),
                        "contentDisplay",
                        c.contentDisplay(),
                        "disclosureType",
                        nullable(c.disclosureType()),
                        "configurationRef",
                        nullable(c.configurationRef()),
                        "shouldBeDisclosed",
                        nullableBool(c.shouldBeDisclosed()),
                        "issues",
                        issues(c.issues())));
    }

    private static JsonValue slot(SlotValue v) {
        return switch (v) {
            case CustomSlotText t -> obj(Map.of("custom", str(t.custom())));
            case TemplateSlotRef t -> obj(Map.of("templateRef", str(t.templateRef())));
        };
    }

    public static JsonObject configuration(DisclosureConfiguration c) {
        return obj(
                Map.of(
                        "name",
                        str(c.name()),
                        "issues",
                        issues(c.issues()),
                        "placementRefs",
                        arr(c.placementRefs(), Wire::str),
                        "slots",
                        map(c.slots(), v -> map(v, Wire::slot))));
    }

    public static JsonObject placement(DisclosurePlacement p) {
        return obj(
                Map.of(
                        "name",
                        str(p.name()),
                        "issues",
                        issues(p.issues()),
                        "schema",
                        obj(
                                Map.of(
                                        "schemaName",
                                        str(p.schema().schemaName()),
                                        "schemaVersion",
                                        str(p.schema().schemaVersion()))),
                        "renderScript",
                        obj(
                                Map.of(
                                        "fileName",
                                        str(p.renderScript().fileName()),
                                        "scriptReleaseVersion",
                                        str(p.renderScript().scriptReleaseVersion()))),
                        "rawParams",
                        p.rawParams(),
                        "slotBindings",
                        map(p.slotBindings(), Wire::str)));
    }

    public static JsonObject template(DisclosureTextTemplate t) {
        return obj(
                Map.of(
                        "name",
                        str(t.name()),
                        "issues",
                        issues(t.issues()),
                        "texts",
                        map(t.texts(), Wire::str)));
    }

    public static JsonObject page(DisclosurePage p) {
        return obj(Map.of("pageUrl", str(p.pageUrl()), "content", arr(p.content(), Wire::content)));
    }

    public static JsonObject snapshot(DisclosureSnapshot s) {
        return obj(
                Map.of(
                        "channelDetails",
                        obj(
                                Map.of(
                                        "displayName",
                                        str(s.channelDetails().displayName()),
                                        "paths",
                                        paths(s.channelDetails().paths()),
                                        "visitorPreferredDisclosureLanguageMode",
                                        str(
                                                s.languageSettings()
                                                        .preferredMode()
                                                        .map(Enum::name)
                                                        .orElse("")),
                                        "visitorFallbackDisclosureLanguageBcp47",
                                        str(
                                                s.languageSettings()
                                                        .fallbackLanguageBcp47()
                                                        .orElse("")),
                                        "pushApiStatus",
                                        JsonNull.INSTANCE)),
                        "configurations",
                        map(s.configurations(), Wire::configuration),
                        "placements",
                        map(s.placements(), Wire::placement),
                        "textTemplates",
                        map(s.textTemplates(), Wire::template),
                        "pages",
                        arr(s.pages(), Wire::page)));
    }
}
