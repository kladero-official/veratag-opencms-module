package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.model.*;
import java.sql.*;
import java.time.ZoneOffset;
import java.util.ArrayList;

public final class PushHistoryRepository {
    public void append(Connection tx, PushHistoryEntry entry) throws SQLException {
        try (var p =
                tx.prepareStatement(
                        "INSERT INTO push_history(received_at,instruction,ref,success,error) VALUES(?,?,?,?,?)")) {
            p.setObject(1, entry.receivedAt().atOffset(ZoneOffset.UTC));
            p.setString(2, entry.instruction());
            SqlValues.text(p, 3, entry.ref());
            p.setBoolean(4, entry.appliedSuccessfully());
            SqlValues.text(p, 5, entry.errorMessage());
            p.executeUpdate();
        }
    }

    public PushHistoryPage page(Connection tx, int oneBasedPage, int pageSize) throws SQLException {
        int page = Math.max(1, oneBasedPage), size = pageSize <= 0 ? 5 : Math.min(pageSize, 200);
        long count;
        try (var p = tx.prepareStatement("SELECT COUNT(*) FROM push_history");
                var row = p.executeQuery()) {
            if (!row.next()) throw new SQLException("History count missing");
            count = row.getLong(1);
        }
        var rows = new ArrayList<PushHistoryPage.Row>();
        try (var p =
                tx.prepareStatement(
                        "SELECT * FROM push_history ORDER BY received_at DESC,id DESC LIMIT ? OFFSET ?")) {
            p.setInt(1, size);
            p.setLong(2, (long) (page - 1) * size);
            try (var row = p.executeQuery()) {
                while (row.next())
                    rows.add(
                            new PushHistoryPage.Row(
                                    row.getLong("id"),
                                    new PushHistoryEntry(
                                            SqlValues.instant(row, "received_at").orElseThrow(),
                                            row.getString("instruction"),
                                            SqlValues.text(row, "ref"),
                                            row.getBoolean("success"),
                                            SqlValues.text(row, "error"))));
            }
        }
        return new PushHistoryPage(rows, count, page - 1, size);
    }

    public void clear(Connection tx) throws SQLException {
        try (var p = tx.prepareStatement("DELETE FROM push_history")) {
            p.executeUpdate();
        }
    }
}
