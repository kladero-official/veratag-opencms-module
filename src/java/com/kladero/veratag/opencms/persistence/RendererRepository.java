package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.model.*;
import java.sql.*;
import java.util.*;

public final class RendererRepository {
    private final DisclosureRepository disclosures;

    public RendererRepository(DisclosureRepository disclosures) {
        this.disclosures = disclosures;
    }

    public List<RendererRequirement> required(Connection tx) throws SQLException {
        var result = new LinkedHashSet<RendererRequirement>();
        var snapshot = disclosures.snapshot(tx);
        for (var placement : snapshot.placements().values()) result.add(placement.renderScript());
        return result.stream().sorted(Comparator.comparing(RendererRequirement::fileName)).toList();
    }

    public List<RendererStatus> status(Connection tx) throws SQLException {
        var result = new ArrayList<RendererStatus>();
        try (var p = tx.prepareStatement("SELECT * FROM renderer_status ORDER BY file_name");
                var row = p.executeQuery()) {
            while (row.next()) {
                long size = row.getLong("byte_count");
                var length = row.wasNull() ? OptionalLong.empty() : OptionalLong.of(size);
                result.add(
                        new RendererStatus(
                                row.getString("file_name"),
                                row.getString("required_version"),
                                SqlValues.text(row, "cached_version"),
                                SqlValues.text(row, "sha256"),
                                length,
                                SqlValues.instant(row, "last_attempt_at"),
                                SqlValues.instant(row, "last_success_at"),
                                row.getInt("status_code"),
                                StatusSource.valueOf(row.getString("status_source")),
                                row.getString("message")));
            }
        }
        return List.copyOf(result);
    }

    public void saveStatus(Connection tx, RendererStatus v) throws SQLException {
        try (var p =
                tx.prepareStatement(
                        "MERGE INTO renderer_status(file_name,required_version,cached_version,sha256,byte_count,last_attempt_at,last_success_at,status_code,status_source,message) KEY(file_name) VALUES(?,?,?,?,?,?,?,?,?,?)")) {
            p.setString(1, v.fileName());
            p.setString(2, v.requiredVersion());
            SqlValues.text(p, 3, v.cachedVersion());
            SqlValues.text(p, 4, v.sha256());
            if (v.byteCount().isPresent()) p.setLong(5, v.byteCount().getAsLong());
            else p.setNull(5, Types.BIGINT);
            SqlValues.instant(p, 6, v.lastAttemptAt());
            SqlValues.instant(p, 7, v.lastSuccessAt());
            p.setInt(8, v.statusCode());
            p.setString(9, v.statusSource().name());
            p.setString(10, v.message());
            p.executeUpdate();
        }
    }

    public void remove(Connection tx, String filename) throws SQLException {
        try (var p = tx.prepareStatement("DELETE FROM renderer_status WHERE file_name=?")) {
            p.setString(1, filename);
            p.executeUpdate();
        }
    }

    public void clear(Connection tx) throws SQLException {
        try (var p = tx.prepareStatement("DELETE FROM renderer_status")) {
            p.executeUpdate();
        }
    }
}
