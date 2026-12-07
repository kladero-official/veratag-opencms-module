package com.kladero.veratag.opencms.sync;

import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.persistence.DisclosureRepository;
import java.sql.*;
import java.time.ZoneOffset;
import java.util.*;

public final class IssueAggregator {
    private final DisclosureRepository disclosures;

    public IssueAggregator(DisclosureRepository disclosures) {
        this.disclosures = disclosures;
    }

    public void reconcileAll(Connection tx) throws SQLException {
        try (var delete = tx.prepareStatement("DELETE FROM content_issue")) {
            delete.executeUpdate();
        }
        var snapshot = disclosures.snapshot(tx);
        for (var page : snapshot.pages())
            for (var item : page.content()) {
                try (var p =
                        tx.prepareStatement(
                                "SELECT c.id FROM content_item c JOIN page p ON p.id=c.page_id WHERE p.page_url=? AND c.content_id=?")) {
                    p.setString(1, page.pageUrl());
                    p.setString(2, item.contentId());
                    try (var row = p.executeQuery()) {
                        if (!row.next()) throw new SQLException("Missing issue owner");
                        aggregate(tx, row.getLong(1), item, snapshot);
                    }
                }
            }
    }

    private void aggregate(
            Connection tx, long id, DisclosureContent item, DisclosureSnapshot snapshot)
            throws SQLException {
        add(tx, id, "content", item.contentId(), item.issues());
        if (item.configurationRef().isEmpty()) return;
        String ref = item.configurationRef().get();
        var config = snapshot.configurations().get(ref);
        if (config == null) return;
        add(tx, id, "configuration", ref, config.issues());
        for (String placementRef : new LinkedHashSet<>(config.placementRefs())) {
            var p = snapshot.placements().get(placementRef);
            if (p != null) add(tx, id, "placement", placementRef, p.issues());
        }
        var templates = new LinkedHashSet<String>();
        for (var slot : config.slots().values())
            for (var value : slot.values())
                if (value instanceof TemplateSlotRef template)
                    templates.add(template.templateRef());
        for (String t : templates) {
            var template = snapshot.textTemplates().get(t);
            if (template != null) add(tx, id, "text_template", t, template.issues());
        }
    }

    private void add(Connection tx, long item, String kind, String ref, List<Issue> issues)
            throws SQLException {
        try (var p =
                tx.prepareStatement(
                        "INSERT INTO content_issue(content_item_id,source_kind,source_ref,issue_id,reason,impact,message,detected_at) VALUES(?,?,?,?,?,?,?,?)")) {
            for (var issue : issues) {
                p.setLong(1, item);
                p.setString(2, kind);
                p.setString(3, ref);
                p.setLong(4, issue.id());
                p.setString(5, issue.reason());
                p.setString(6, issue.impact().name());
                p.setString(7, issue.message());
                p.setObject(8, issue.detectedAt().atOffset(ZoneOffset.UTC));
                p.addBatch();
            }
            p.executeBatch();
        }
    }
}
