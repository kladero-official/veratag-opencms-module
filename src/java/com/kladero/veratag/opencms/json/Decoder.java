package com.kladero.veratag.opencms.json;

import com.kladero.veratag.opencms.model.*;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;

public final class Decoder {
    private static ModelFailure invalid(String field) {
        return new ModelFailure("invalid_payload", 400, "Invalid or missing field: " + field + ".");
    }

    public static JsonObject object(JsonValue v, String field) {
        if (v instanceof JsonObject o) return o;
        throw invalid(field);
    }

    public static JsonValue field(JsonObject o, String key) {
        JsonValue v = o.values().get(key);
        if (v == null) throw invalid(key);
        return v;
    }

    public static String string(JsonValue v, String field) {
        if (v instanceof JsonString s) return s.value();
        throw invalid(field);
    }

    public static String text(JsonObject o, String key) {
        return string(field(o, key), key);
    }

    public static Optional<String> optionalText(JsonObject o, String key) {
        JsonValue v = field(o, key);
        return v == JsonNull.INSTANCE ? Optional.empty() : Optional.of(string(v, key));
    }

    public static boolean bool(JsonObject o, String key) {
        if (field(o, key) instanceof JsonBoolean b) return b.value();
        throw invalid(key);
    }

    public static Optional<Boolean> optionalBool(JsonObject o, String key) {
        return field(o, key) == JsonNull.INSTANCE ? Optional.empty() : Optional.of(bool(o, key));
    }

    public static long integer(JsonObject o, String key) {
        if (field(o, key) instanceof JsonNumber n
                && n.value().stripTrailingZeros().scale() <= 0
                && n.value().compareTo(java.math.BigDecimal.valueOf(Long.MIN_VALUE)) >= 0
                && n.value().compareTo(java.math.BigDecimal.valueOf(Long.MAX_VALUE)) <= 0)
            return n.value().longValue();
        throw invalid(key);
    }

    private static <T> List<T> array(JsonValue v, String field, Function<JsonValue, T> decode) {
        if (v instanceof JsonArray a) return a.values().stream().map(decode).toList();
        throw invalid(field);
    }

    private static <T> Map<String, T> map(
            JsonValue v, String field, Function<JsonValue, T> decode) {
        var result = new LinkedHashMap<String, T>();
        object(v, field)
                .values()
                .forEach(
                        (key, value) ->
                                result.put(Values.required(key, field), decode.apply(value)));
        return Values.ordered(result);
    }

    private static <E extends Enum<E>> E enumeration(String value, E[] values, String field) {
        for (E item : values) if (item.name().equals(value)) return item;
        throw invalid(field);
    }

    public DisclosureSnapshot snapshot(JsonValue input) {
        var o = object(input, "snapshot");
        var channel = object(field(o, "channelDetails"), "channelDetails");
        return new DisclosureSnapshot(
                channel(channel),
                language(channel),
                map(field(o, "configurations"), "configurations", this::configuration),
                map(field(o, "placements"), "placements", this::placement),
                map(field(o, "textTemplates"), "textTemplates", this::template),
                array(field(o, "pages"), "pages", this::page));
    }

    public ChannelDetails channel(JsonObject channel) {
        var p = object(field(channel, "paths"), "paths");
        return new ChannelDetails(
                text(channel, "displayName"),
                new ChannelPaths(
                        text(p, "channelDashboardPath"),
                        text(p, "channelDisclosureConfigurationsPath"),
                        text(p, "channelDisclosureTextTemplatesPath"),
                        text(p, "channelDisclosurePlacementsPath"),
                        text(p, "channelContentManagementPath"),
                        text(p, "channelSettingsPath")));
    }

    public LanguageSettings language(JsonObject channel) {
        return new LanguageSettings(
                Optional.of(
                        enumeration(
                                text(channel, "visitorPreferredDisclosureLanguageMode"),
                                PreferredMode.values(),
                                "visitorPreferredDisclosureLanguageMode")),
                Optional.of(text(channel, "visitorFallbackDisclosureLanguageBcp47")),
                true);
    }

    public LanguageSettings channelUpdateLanguage(JsonObject channel, LanguageSettings previous) {
        String mode =
                channel.values().containsKey("visitorPreferredDisclosureLanguageMode")
                        ? text(channel, "visitorPreferredDisclosureLanguageMode").trim()
                        : "";
        String fallback =
                channel.values().containsKey("visitorFallbackDisclosureLanguageBcp47")
                        ? text(channel, "visitorFallbackDisclosureLanguageBcp47").trim()
                        : "";
        if (mode.isEmpty() || fallback.isEmpty()) return previous;
        return new LanguageSettings(
                Optional.of(
                        enumeration(
                                mode,
                                PreferredMode.values(),
                                "visitorPreferredDisclosureLanguageMode")),
                Optional.of(fallback),
                true);
    }

    public LanguageSettings updatedLanguage(JsonValue input) {
        var o = object(input, "language");
        return new LanguageSettings(
                Optional.of(
                        enumeration(
                                text(o, "preferredMode"), PreferredMode.values(), "preferredMode")),
                Optional.of(text(o, "fallbackLanguageBcp47")),
                true);
    }

    public static Instant instant(String value, String field) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException failure) {
            throw invalid(field);
        }
    }

    private Issue issue(JsonValue value) {
        var o = object(value, "issue");
        return new Issue(
                integer(o, "id"),
                text(o, "reason"),
                enumeration(text(o, "impact"), IssueImpact.values(), "impact"),
                text(o, "message"),
                instant(text(o, "detectedAt"), "detectedAt"));
    }

    private List<Issue> issues(JsonObject o) {
        return array(field(o, "issues"), "issues", this::issue);
    }

    public DisclosureContent content(JsonValue value) {
        var o = object(value, "content");
        return new DisclosureContent(
                text(o, "contentId"),
                text(o, "contentType"),
                text(o, "contentHtmlTag"),
                object(field(o, "contentDisplay"), "contentDisplay"),
                optionalText(o, "disclosureType"),
                optionalText(o, "configurationRef"),
                optionalBool(o, "shouldBeDisclosed"),
                issues(o));
    }

    public DisclosurePage page(JsonValue value) {
        var o = object(value, "page");
        return new DisclosurePage(
                text(o, "pageUrl"), array(field(o, "content"), "content", this::content));
    }

    private SlotValue slot(JsonValue value) {
        var o = object(value, "slot");
        if (o.values().size() != 1) throw invalid("slot");
        if (o.values().containsKey("custom")) return new CustomSlotText(text(o, "custom"));
        if (o.values().containsKey("templateRef"))
            return new TemplateSlotRef(text(o, "templateRef"));
        throw invalid("slot");
    }

    public DisclosureConfiguration configuration(JsonValue value) {
        var o = object(value, "configuration");
        return new DisclosureConfiguration(
                text(o, "name"),
                issues(o),
                array(field(o, "placementRefs"), "placementRefs", v -> string(v, "placementRef")),
                map(field(o, "slots"), "slots", v -> map(v, "slot languages", this::slot)));
    }

    public DisclosurePlacement placement(JsonValue value) {
        var o = object(value, "placement");
        var schema = object(field(o, "schema"), "schema");
        var script = object(field(o, "renderScript"), "renderScript");
        return new DisclosurePlacement(
                text(o, "name"),
                issues(o),
                new PlacementSchema(text(schema, "schemaName"), text(schema, "schemaVersion")),
                new RendererRequirement(
                        text(script, "fileName"), text(script, "scriptReleaseVersion")),
                object(field(o, "rawParams"), "rawParams"),
                map(field(o, "slotBindings"), "slotBindings", v -> string(v, "slotBinding")));
    }

    public DisclosureTextTemplate template(JsonValue value) {
        var o = object(value, "textTemplate");
        return new DisclosureTextTemplate(
                text(o, "name"),
                issues(o),
                map(field(o, "texts"), "texts", v -> string(v, "text")));
    }

    public PushEnvelope pushEnvelope(JsonValue input) {
        var o = object(input, "push payload");
        return new PushEnvelope(text(o, "instruction").trim(), object(field(o, "data"), "data"));
    }

    public SettingsChange settingsChange(JsonValue input) {
        var o = object(input, "settings");
        if (!Set.of("apiKey").containsAll(o.values().keySet())) throw invalid("settings");
        return new SettingsChange(
                o.values().containsKey("apiKey")
                        ? Optional.of(text(o, "apiKey"))
                        : Optional.empty());
    }

    private static String single(Map<String, List<String>> query, String key, String defaultValue) {
        var values = query.get(key);
        if (values == null) return defaultValue;
        if (values.size() != 1) throw invalid(key);
        return values.getFirst();
    }

    private static int number(String value, String field) {
        if (!value.matches("-?[0-9]{1,9}")) throw invalid(field);
        return Integer.parseInt(value);
    }

    private static List<String> filters(Map<String, List<String>> query, String field) {
        return query.getOrDefault(field, List.of()).stream().filter(s -> !s.isBlank()).toList();
    }

    public ContentQuery contentQuery(Map<String, List<String>> query) {
        if (!Set.of(
                        "searchText",
                        "contentType[]",
                        "disclosureType[]",
                        "pageUrl[]",
                        "isDisclosed",
                        "issueImpact[]",
                        "sortBy",
                        "sortDir",
                        "pageNumber",
                        "pageSize")
                .containsAll(query.keySet())) throw invalid("query");
        String disclosed = single(query, "isDisclosed", "");
        Optional<Boolean> flag =
                switch (disclosed) {
                    case "" -> Optional.empty();
                    case "true", "1" -> Optional.of(true);
                    case "false", "0" -> Optional.of(false);
                    default -> throw invalid("isDisclosed");
                };
        int size = number(single(query, "pageSize", "15"), "pageSize");
        return new ContentQuery(
                single(query, "searchText", "").trim(),
                filters(query, "contentType[]"),
                filters(query, "disclosureType[]"),
                filters(query, "pageUrl[]"),
                flag,
                filters(query, "issueImpact[]").stream()
                        .map(v -> enumeration(v, IssueFilter.values(), "issueImpact"))
                        .toList(),
                enumeration(single(query, "sortBy", "ADDED_ORDER"), ContentSort.values(), "sortBy"),
                enumeration(single(query, "sortDir", "desc"), SortDirection.values(), "sortDir"),
                Math.max(1, number(single(query, "pageNumber", "1"), "pageNumber")),
                size <= 0 ? 15 : Math.min(size, 100));
    }
}
