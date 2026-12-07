package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.config.RuntimeSettings;
import com.kladero.veratag.opencms.json.*;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.storage.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public final class SettingsRepository {
    private final JsonCodec codec;

    public SettingsRepository(JsonCodec codec) {
        this.codec = codec;
    }

    public RuntimeSettings load(Connection tx) throws SQLException {
        try (var s = tx.prepareStatement("SELECT value_json FROM settings WHERE name='runtime'");
                var row = s.executeQuery()) {
            if (!row.next()) return RuntimeSettings.initial();
            var value =
                    Decoder.object(
                            codec.parse(row.getString(1).getBytes(StandardCharsets.UTF_8)),
                            "runtime settings");
            return new RuntimeSettings(
                    Decoder.bool(value, "connected"),
                    Decoder.bool(value, "pushEnabled"),
                    Decoder.optionalText(value, "verificationToken"),
                    Decoder.bool(value, "resetInProgress"),
                    Decoder.optionalText(value, "lastPushReceivedAt")
                            .map(v -> Decoder.instant(v, "lastPushReceivedAt")),
                    Decoder.optionalText(value, "nextRendererDueAt")
                            .map(v -> Decoder.instant(v, "nextRendererDueAt")));
        }
    }

    public void save(Connection tx, RuntimeSettings value) throws SQLException {
        var json =
                Wire.obj(
                        Map.of(
                                "connected",
                                Wire.bool(value.hasConnectedSuccessfullyAtLeastOnce()),
                                "pushEnabled",
                                Wire.bool(value.pushEnabled()),
                                "verificationToken",
                                Wire.nullable(value.verificationToken()),
                                "resetInProgress",
                                Wire.bool(value.resetInProgress()),
                                "lastPushReceivedAt",
                                Wire.nullable(value.lastPushReceivedAt().map(Instant::toString)),
                                "nextRendererDueAt",
                                Wire.nullable(value.nextRendererDueAt().map(Instant::toString))));
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO settings(name,value_json) KEY(name) VALUES('runtime',?)")) {
            s.setString(1, new String(codec.encode(json), StandardCharsets.UTF_8));
            s.executeUpdate();
        }
    }

    public Optional<EncryptedSecret> secret(Connection tx, SecretName name) throws SQLException {
        try (var s = tx.prepareStatement("SELECT nonce,ciphertext FROM secrets WHERE name=?")) {
            s.setString(1, name.name());
            try (var row = s.executeQuery()) {
                return row.next()
                        ? Optional.of(new EncryptedSecret(row.getBytes(1), row.getBytes(2)))
                        : Optional.empty();
            }
        }
    }

    public void saveSecret(Connection tx, SecretName name, EncryptedSecret value)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO secrets(name,nonce,ciphertext) KEY(name) VALUES(?,?,?)")) {
            s.setString(1, name.name());
            s.setBytes(2, value.nonce());
            s.setBytes(3, value.ciphertext());
            s.executeUpdate();
        }
    }

    public void deleteSecret(Connection tx, SecretName name) throws SQLException {
        try (var s = tx.prepareStatement("DELETE FROM secrets WHERE name=?")) {
            s.setString(1, name.name());
            s.executeUpdate();
        }
    }

    public SyncStatus pullStatus(Connection tx) throws SQLException {
        try (var s = tx.prepareStatement("SELECT * FROM pull_status WHERE singleton_id=1");
                var row = s.executeQuery()) {
            if (!row.next()) return RuntimeSettings.initialPull();
            return new SyncStatus(
                    row.getBoolean("success"),
                    row.getInt("status_code"),
                    StatusSource.valueOf(row.getString("status_source")),
                    row.getString("message"),
                    SqlValues.instant(row, "last_attempt_at"),
                    SqlValues.instant(row, "last_success_at"),
                    SqlValues.integer(row, "received_count"),
                    SqlValues.instant(row, "next_due_at"));
        }
    }

    public OptionalLong latestBatchId(Connection tx) throws SQLException {
        try (var s =
                        tx.prepareStatement(
                                "SELECT id FROM pull_batch ORDER BY id DESC FETCH FIRST 1 ROW ONLY");
                var row = s.executeQuery()) {
            return row.next() ? OptionalLong.of(row.getLong(1)) : OptionalLong.empty();
        }
    }

    public void savePullStatus(Connection tx, SyncStatus value, OptionalLong batchId)
            throws SQLException {
        try (var s =
                tx.prepareStatement(
                        "MERGE INTO pull_status(singleton_id,last_attempt_at,last_success_at,success,status_code,status_source,message,received_count,next_due_at,batch_id) KEY(singleton_id) VALUES(1,?,?,?,?,?,?,?,?,?)")) {
            SqlValues.instant(s, 1, value.lastAttemptAt());
            SqlValues.instant(s, 2, value.lastSuccessAt());
            s.setBoolean(3, value.success());
            s.setInt(4, value.statusCode());
            s.setString(5, value.statusSource().name());
            s.setString(6, value.message());
            SqlValues.integer(s, 7, value.receivedCount());
            SqlValues.instant(s, 8, value.nextDueAt());
            if (batchId.isPresent()) s.setLong(9, batchId.getAsLong());
            else s.setNull(9, Types.BIGINT);
            s.executeUpdate();
        }
    }

    public void clear(Connection tx) throws SQLException {
        try (var s = tx.createStatement()) {
            s.executeUpdate("DELETE FROM settings");
            s.executeUpdate("DELETE FROM secrets WHERE name<>'HOST_KEY_SENTINEL'");
            s.executeUpdate("DELETE FROM pull_status");
        }
    }
}
