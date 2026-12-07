package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.serving.PageAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;

public final class DisclosureRepository {
    private enum Dictionary {
        configuration,
        placement,
        text_template
    }

    private final JsonCodec codec;
    private final Decoder decoder = new Decoder();

    public DisclosureRepository(JsonCodec codec) {
        this.codec = codec;
    }

    private String encode(JsonValue value) {
        return new String(codec.encode(value), StandardCharsets.UTF_8);
    }

    private JsonValue decode(String text) {
        return codec.parse(text.getBytes(StandardCharsets.UTF_8));
    }

    public void saveChannel(Connection tx, ChannelDetails details, LanguageSettings language)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO channel(singleton_id,display_name,paths_json,preferred_mode,fallback_language,synced) KEY(singleton_id) VALUES(1,?,?,?,?,?)")) {
            s.setString(1, details.displayName());
            s.setString(2, encode(Wire.paths(details.paths())));
            s.setString(3, language.preferredMode().map(Enum::name).orElse(""));
            s.setString(4, language.fallbackLanguageBcp47().orElse(""));
            s.setBoolean(5, language.hasBeenSynced());
            s.executeUpdate();
        }
    }

    public long replaceSnapshot(Connection tx, DisclosureSnapshot value, Instant now)
            throws SQLException {
        var before = snapshot(tx);
        try (var s = tx.createStatement()) {
            s.executeUpdate("DELETE FROM page");
            s.executeUpdate("DELETE FROM pull_batch");
        }
        saveChannel(tx, value.channelDetails(), value.languageSettings());
        for (var e : value.configurations().entrySet())
            upsertConfiguration(tx, e.getKey(), e.getValue());
        for (var e : value.placements().entrySet()) upsertPlacement(tx, e.getKey(), e.getValue());
        for (var e : value.textTemplates().entrySet())
            upsertTextTemplate(tx, e.getKey(), e.getValue());
        for (var page : value.pages())
            for (var c : page.content()) upsertContent(tx, page.pageUrl(), c);
        collectDetached(tx, before);
        try (var s =
                tx.prepareStatement(
                        "INSERT INTO pull_batch(received_at,received_count) VALUES(?,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
            s.setObject(1, now.atOffset(ZoneOffset.UTC));
            s.setInt(2, value.contentCount());
            s.executeUpdate();
            try (var row = s.getGeneratedKeys()) {
                if (!row.next()) throw new SQLException("Missing pull batch id");
                return row.getLong(1);
            }
        }
    }

    private long pageId(Connection tx, String pageUrl) throws SQLException {
        URI uri = PageAddress.storedUri(pageUrl);
        var normalized = PageAddress.absolute(uri);
        try (var p =
                tx.prepareStatement(
                        "MERGE INTO page(page_url,normalized_absolute,normalized_path) KEY(page_url) VALUES(?,?,?)")) {
            p.setString(1, pageUrl);
            SqlValues.text(p, 2, normalized);
            p.setString(3, PageAddress.path(uri));
            p.executeUpdate();
        }
        try (var p = tx.prepareStatement("SELECT id FROM page WHERE page_url=?")) {
            p.setString(1, pageUrl);
            try (var row = p.executeQuery()) {
                if (!row.next()) throw new SQLException("Missing page row");
                return row.getLong(1);
            }
        }
    }

    public void upsertContent(Connection tx, String pageUrl, DisclosureContent c)
            throws SQLException {
        long page = pageId(tx, pageUrl);
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO content_item(page_id,content_id,content_type,content_html_tag,display_json,disclosure_type,configuration_ref,should_be_disclosed,own_issues_json) KEY(page_id,content_id) VALUES(?,?,?,?,?,?,?,?,?)")) {
            s.setLong(1, page);
            s.setString(2, c.contentId());
            s.setString(3, c.contentType());
            s.setString(4, c.contentHtmlTag());
            s.setString(5, encode(c.contentDisplay()));
            SqlValues.text(s, 6, c.disclosureType());
            SqlValues.text(s, 7, c.configurationRef());
            SqlValues.bool(s, 8, c.shouldBeDisclosed());
            s.setString(9, encode(Wire.issues(c.issues())));
            s.executeUpdate();
        }
    }

    public void deleteContent(Connection tx, String pageUrl, String contentId) throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "DELETE FROM content_item WHERE page_id IN (SELECT id FROM page WHERE page_url=?) AND content_id=?")) {
            s.setString(1, pageUrl);
            s.setString(2, contentId);
            s.executeUpdate();
        }
        try (var s = tx.createStatement()) {
            s.executeUpdate(
                    "DELETE FROM page WHERE NOT EXISTS (SELECT 1 FROM content_item WHERE page_id=page.id)");
        }
    }

    private DisclosureContent content(ResultSet row) throws SQLException {
        return decoder.content(
                Wire.obj(
                        Map.of(
                                "contentId",
                                Wire.str(row.getString("content_id")),
                                "contentType",
                                Wire.str(row.getString("content_type")),
                                "contentHtmlTag",
                                Wire.str(row.getString("content_html_tag")),
                                "contentDisplay",
                                decode(row.getString("display_json")),
                                "disclosureType",
                                Wire.nullable(SqlValues.text(row, "disclosure_type")),
                                "configurationRef",
                                Wire.nullable(SqlValues.text(row, "configuration_ref")),
                                "shouldBeDisclosed",
                                Wire.nullableBool(SqlValues.bool(row, "should_be_disclosed")),
                                "issues",
                                decode(row.getString("own_issues_json")))));
    }

    public Optional<DisclosureContent> findContent(Connection tx, String pageUrl, String contentId)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "SELECT c.* FROM content_item c JOIN page p ON p.id=c.page_id WHERE p.page_url=? AND c.content_id=?")) {
            s.setString(1, pageUrl);
            s.setString(2, contentId);
            try (var row = s.executeQuery()) {
                return row.next() ? Optional.of(content(row)) : Optional.empty();
            }
        }
    }

    private List<DisclosurePage> pages(PreparedStatement s) throws SQLException {
        var result = new LinkedHashMap<String, List<DisclosureContent>>();
        try (var row = s.executeQuery()) {
            while (row.next())
                result.computeIfAbsent(row.getString("page_url"), key -> new ArrayList<>())
                        .add(content(row));
        }
        return result.entrySet().stream()
                .map(e -> new DisclosurePage(e.getKey(), e.getValue()))
                .toList();
    }

    public List<DisclosurePage> matchingPages(Connection tx, PageAddress address)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "SELECT p.page_url,c.* FROM page p JOIN content_item c ON p.id=c.page_id WHERE p.normalized_absolute=? OR (p.normalized_absolute IS NULL AND p.normalized_path=?) ORDER BY p.id,c.id")) {
            s.setString(1, address.normalizedAbsolute());
            s.setString(2, address.normalizedPath());
            return pages(s);
        }
    }

    private <T> Map<String, T> dictionary(
            Connection tx, Dictionary kind, Function<JsonValue, T> parse) throws SQLException {
        var result = new LinkedHashMap<String, T>();
        try (var s =
                        tx.prepareStatement(
                                "SELECT ref,document_json FROM " + kind.name() + " ORDER BY ref");
                var row = s.executeQuery()) {
            while (row.next()) result.put(row.getString(1), parse.apply(decode(row.getString(2))));
        }
        return Values.ordered(result);
    }

    private void upsert(Connection tx, Dictionary kind, String ref, JsonValue value)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO " + kind.name() + "(ref,document_json) KEY(ref) VALUES(?,?)")) {
            s.setString(1, ref);
            s.setString(2, encode(value));
            s.executeUpdate();
        }
    }

    private void delete(Connection tx, Dictionary kind, String ref) throws SQLException {
        try (var s = tx.prepareStatement("DELETE FROM " + kind.name() + " WHERE ref=?")) {
            s.setString(1, ref);
            s.executeUpdate();
        }
    }

    public void upsertConfiguration(Connection tx, String ref, DisclosureConfiguration value)
            throws SQLException {
        upsert(tx, Dictionary.configuration, ref, Wire.configuration(value));
    }

    public void deleteConfiguration(Connection tx, String ref) throws SQLException {
        delete(tx, Dictionary.configuration, ref);
    }

    public void upsertPlacement(Connection tx, String ref, DisclosurePlacement value)
            throws SQLException {
        upsert(tx, Dictionary.placement, ref, Wire.placement(value));
    }

    public void deletePlacement(Connection tx, String ref) throws SQLException {
        delete(tx, Dictionary.placement, ref);
    }

    public void upsertTextTemplate(Connection tx, String ref, DisclosureTextTemplate value)
            throws SQLException {
        upsert(tx, Dictionary.text_template, ref, Wire.template(value));
    }

    public void deleteTextTemplate(Connection tx, String ref) throws SQLException {
        delete(tx, Dictionary.text_template, ref);
    }

    public DisclosureSnapshot snapshot(Connection tx) throws SQLException {
        ChannelDetails details = new ChannelDetails("", new ChannelPaths("", "", "", "", "", ""));
        LanguageSettings language = LanguageSettings.initial();
        try (var s = tx.prepareStatement("SELECT * FROM channel WHERE singleton_id=1");
                var row = s.executeQuery()) {
            if (row.next()) {
                details =
                        decoder.channel(
                                Wire.obj(
                                        Map.of(
                                                "displayName",
                                                Wire.str(row.getString("display_name")),
                                                "paths",
                                                decode(row.getString("paths_json")))));
                if (row.getBoolean("synced"))
                    language =
                            decoder.updatedLanguage(
                                    Wire.obj(
                                            Map.of(
                                                    "preferredMode",
                                                    Wire.str(row.getString("preferred_mode")),
                                                    "fallbackLanguageBcp47",
                                                    Wire.str(row.getString("fallback_language")))));
            }
        }
        try (var s =
                tx.prepareStatement(
                        "SELECT p.page_url,c.* FROM page p JOIN content_item c ON p.id=c.page_id ORDER BY p.id,c.id")) {
            return new DisclosureSnapshot(
                    details,
                    language,
                    dictionary(tx, Dictionary.configuration, decoder::configuration),
                    dictionary(tx, Dictionary.placement, decoder::placement),
                    dictionary(tx, Dictionary.text_template, decoder::template),
                    pages(s));
        }
    }

    private static Set<String> configurationRefs(List<DisclosurePage> pages) {
        var refs = new LinkedHashSet<String>();
        for (var page : pages)
            for (var content : page.content()) content.configurationRef().ifPresent(refs::add);
        return refs;
    }

    private static Set<String> placementRefs(Collection<DisclosureConfiguration> configurations) {
        var refs = new LinkedHashSet<String>();
        for (var configuration : configurations) refs.addAll(configuration.placementRefs());
        return refs;
    }

    private static Set<String> templateRefs(Collection<DisclosureConfiguration> configurations) {
        var refs = new LinkedHashSet<String>();
        for (var configuration : configurations)
            for (var slot : configuration.slots().values())
                for (var value : slot.values())
                    if (value instanceof TemplateSlotRef template) refs.add(template.templateRef());
        return refs;
    }

    public void collectDetached(Connection tx, DisclosureSnapshot before) throws SQLException {
        var after = snapshot(tx);
        var detachedConfigurations = configurationRefs(before.pages());
        detachedConfigurations.removeAll(configurationRefs(after.pages()));
        var detachedPlacements = placementRefs(before.configurations().values());
        var detachedTemplates = templateRefs(before.configurations().values());
        for (String ref : detachedConfigurations) {
            var configuration = after.configurations().get(ref);
            if (configuration != null) {
                detachedPlacements.addAll(placementRefs(List.of(configuration)));
                detachedTemplates.addAll(templateRefs(List.of(configuration)));
                deleteConfiguration(tx, ref);
            }
        }
        var remaining = dictionary(tx, Dictionary.configuration, decoder::configuration).values();
        detachedPlacements.removeAll(placementRefs(remaining));
        detachedTemplates.removeAll(templateRefs(remaining));
        for (String ref : detachedPlacements) deletePlacement(tx, ref);
        for (String ref : detachedTemplates) deleteTextTemplate(tx, ref);
    }

    public void clear(Connection tx) throws SQLException {
        try (var s = tx.createStatement()) {
            for (String table :
                    List.of(
                            "page",
                            "configuration",
                            "placement",
                            "text_template",
                            "channel",
                            "pull_batch")) s.executeUpdate("DELETE FROM " + table);
        }
    }
}
