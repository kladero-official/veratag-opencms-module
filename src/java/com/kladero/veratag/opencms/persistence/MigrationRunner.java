package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.model.ModelFailure;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

public final class MigrationRunner {
    private final Database database;

    public MigrationRunner(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    public void migrate() {
        String sql;
        try (var stream =
                MigrationRunner.class.getResourceAsStream(
                        "/com/kladero/veratag/opencms/db/V001__initial.sql")) {
            if (stream == null)
                throw new ModelFailure(
                        "migration_failure", 500, "Schema migration resource missing.");
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new ModelFailure(
                    "migration_failure", 500, "Unable to read schema migration.", failure);
        }
        database.transaction(
                tx -> {
                    try (var st = tx.createStatement()) {
                        st.execute(
                                "CREATE TABLE IF NOT EXISTS schema_history (version INTEGER PRIMARY KEY, applied_at TIMESTAMP WITH TIME ZONE NOT NULL)");
                        int current = version(tx);
                        if (current > 1)
                            throw new ModelFailure(
                                    "schema_version",
                                    500,
                                    "Database schema is newer than this module.");
                        if (current == 1) return 1;
                        for (String command : sql.split(";", -1)) {
                            if (!command.isBlank()) st.execute(command.trim());
                        }
                        try (var insert =
                                tx.prepareStatement(
                                        "INSERT INTO schema_history(version,applied_at) VALUES(1,?)")) {
                            insert.setObject(1, OffsetDateTime.now(ZoneOffset.UTC));
                            insert.executeUpdate();
                        }
                        return 1;
                    }
                });
    }

    private static int version(Connection tx) throws SQLException {
        try (var st = tx.prepareStatement("SELECT COALESCE(MAX(version),0) FROM schema_history");
                var row = st.executeQuery()) {
            if (!row.next()) throw new SQLException("Schema history query returned no result");
            return row.getInt(1);
        }
    }

    public int schemaVersion() {
        return database.read(MigrationRunner::version);
    }
}
