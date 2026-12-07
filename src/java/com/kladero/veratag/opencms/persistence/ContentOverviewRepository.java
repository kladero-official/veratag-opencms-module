package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public final class ContentOverviewRepository {
    private final JsonCodec codec;

    public ContentOverviewRepository(JsonCodec codec) {
        this.codec = codec;
    }

    private record Filter(String sql, List<String> values) {
        private Filter {
            values = List.copyOf(values);
        }

        void bind(PreparedStatement statement) throws SQLException {
            for (int i = 0; i < values.size(); i++) statement.setString(i + 1, values.get(i));
        }
    }

    private static void addIn(
            List<String> terms, List<String> args, String column, List<String> values) {
        if (!values.isEmpty()) {
            terms.add(
                    column
                            + " IN ("
                            + String.join(",", Collections.nCopies(values.size(), "?"))
                            + ")");
            args.addAll(values);
        }
    }

    private static Filter filter(ContentQuery query) {
        var terms = new ArrayList<String>();
        var args = new ArrayList<String>();
        if (!query.searchText().isBlank()) {
            String search = query.searchText().toLowerCase(Locale.ROOT);
            terms.add("(LOCATE(?,LOWER(c.content_id))>0 OR LOCATE(?,LOWER(c.display_json))>0)");
            args.addAll(List.of(search, search));
        }
        addIn(terms, args, "c.content_type", query.contentTypes());
        addIn(terms, args, "c.disclosure_type", query.disclosureTypes());
        addIn(terms, args, "p.page_url", query.pageUrls());
        query.disclosed()
                .ifPresent(
                        value ->
                                terms.add(
                                        value
                                                ? "c.should_be_disclosed=TRUE"
                                                : "COALESCE(c.should_be_disclosed,FALSE)=FALSE"));
        if (!query.issueImpacts().isEmpty()) {
            var impacts =
                    query.issueImpacts().stream()
                            .filter(i -> i != IssueFilter.none)
                            .map(Enum::name)
                            .toList();
            var choices = new ArrayList<String>();
            if (!impacts.isEmpty()) {
                choices.add(
                        "EXISTS (SELECT 1 FROM content_issue i WHERE i.content_item_id=c.id AND i.impact IN ("
                                + String.join(",", Collections.nCopies(impacts.size(), "?"))
                                + "))");
                args.addAll(impacts);
            }
            if (query.issueImpacts().contains(IssueFilter.none))
                choices.add(
                        "NOT EXISTS (SELECT 1 FROM content_issue i WHERE i.content_item_id=c.id)");
            terms.add("(" + String.join(" OR ", choices) + ")");
        }
        return new Filter(terms.isEmpty() ? "" : " WHERE " + String.join(" AND ", terms), args);
    }

    private static final String FROM =
            " FROM content_item c JOIN page p ON p.id=c.page_id LEFT JOIN configuration cfg ON cfg.ref=c.configuration_ref";

    public JsonObject page(Connection tx, ContentQuery query) throws SQLException {
        Filter filter = filter(query);
        long total;
        try (var statement = tx.prepareStatement("SELECT COUNT(*)" + FROM + filter.sql())) {
            filter.bind(statement);
            try (var row = statement.executeQuery()) {
                if (!row.next()) throw new SQLException("Missing content count");
                total = row.getLong(1);
            }
        }
        String column =
                switch (query.sortBy()) {
                    case ADDED_ORDER -> "c.id";
                    case CONTENT_TYPE -> "c.content_type";
                    case DISCLOSURE_TYPE -> "c.disclosure_type";
                    case PAGE_URL -> "p.page_url";
                };
        String direction = query.sortDir() == SortDirection.asc ? " ASC" : " DESC";
        var items = new ArrayList<JsonValue>();
        try (var statement =
                tx.prepareStatement(
                        "SELECT c.*, p.page_url, cfg.document_json"
                                + FROM
                                + filter.sql()
                                + " ORDER BY "
                                + column
                                + direction
                                + ", c.id ASC"
                                + " LIMIT ? OFFSET ?")) {
            filter.bind(statement);
            statement.setInt(filter.values().size() + 1, query.pageSize());
            statement.setLong(
                    filter.values().size() + 2, (long) (query.pageNumber() - 1) * query.pageSize());
            try (var row = statement.executeQuery()) {
                while (row.next()) items.add(item(tx, row));
            }
        }
        return pagination(items, total, query.pageNumber() - 1, query.pageSize());
    }

    private JsonObject item(Connection tx, ResultSet row) throws SQLException {
        var fields = new LinkedHashMap<String, JsonValue>();
        fields.put("id", Wire.str(row.getString("content_id")));
        fields.put("pageUrl", Wire.str(row.getString("page_url")));
        fields.put("contentType", Wire.str(row.getString("content_type")));
        fields.put("contentHtmlTag", Wire.str(row.getString("content_html_tag")));
        fields.put(
                "contentDisplay",
                codec.parse(row.getString("display_json").getBytes(StandardCharsets.UTF_8)));
        fields.put("disclosureType", Wire.nullable(SqlValues.text(row, "disclosure_type")));
        fields.put("configurationRef", Wire.nullable(SqlValues.text(row, "configuration_ref")));
        fields.put(
                "configurationName",
                Wire.nullable(
                        SqlValues.text(row, "document_json")
                                .map(
                                        text ->
                                                Decoder.text(
                                                        Decoder.object(
                                                                codec.parse(
                                                                        text.getBytes(
                                                                                StandardCharsets
                                                                                        .UTF_8)),
                                                                "configuration"),
                                                        "name"))));
        fields.put("isDisclosed", Wire.nullableBool(SqlValues.bool(row, "should_be_disclosed")));
        var issues = new ArrayList<JsonValue>();
        try (var statement =
                tx.prepareStatement(
                        "SELECT * FROM content_issue WHERE content_item_id=? ORDER BY id")) {
            statement.setLong(1, row.getLong("id"));
            try (var issue = statement.executeQuery()) {
                while (issue.next())
                    issues.add(
                            Wire.obj(
                                    Map.of(
                                            "id",
                                            Wire.num(issue.getLong("issue_id")),
                                            "reason",
                                            Wire.str(issue.getString("reason")),
                                            "impact",
                                            Wire.str(issue.getString("impact")),
                                            "message",
                                            Wire.str(issue.getString("message")),
                                            "detectedAt",
                                            Wire.str(
                                                    SqlValues.instant(issue, "detected_at")
                                                            .orElseThrow()
                                                            .toString()))));
            }
        }
        fields.put("issues", new JsonArray(issues));
        return Wire.obj(fields);
    }

    public JsonObject pageUrls(Connection tx) throws SQLException {
        var entries = new ArrayList<JsonValue>();
        try (var statement =
                        tx.prepareStatement(
                                "SELECT p.page_url, COUNT(c.id) AS content_count FROM page p JOIN content_item c ON p.id=c.page_id GROUP BY p.page_url ORDER BY p.page_url");
                var row = statement.executeQuery()) {
            while (row.next())
                entries.add(
                        Wire.obj(
                                Map.of(
                                        "pageUrl",
                                        Wire.str(row.getString("page_url")),
                                        "contentCount",
                                        Wire.num(row.getLong("content_count")))));
        }
        return Wire.obj(Map.of("pageUrls", new JsonArray(entries)));
    }

    public static JsonObject pagination(List<JsonValue> items, long count, int page, int size) {
        long pages = count == 0 ? 0 : 1 + (count - 1) / size;
        return Wire.obj(
                Map.of(
                        "content",
                        new JsonArray(items),
                        "totalPages",
                        Wire.num(pages),
                        "totalElements",
                        Wire.num(count),
                        "pageNumber",
                        Wire.num(page),
                        "pageSize",
                        Wire.num(size),
                        "first",
                        Wire.bool(page == 0),
                        "last",
                        Wire.bool(page + 1 >= pages),
                        "numberOfElements",
                        Wire.num(items.size()),
                        "empty",
                        Wire.bool(items.isEmpty())));
    }
}
