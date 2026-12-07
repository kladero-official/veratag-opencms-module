package com.kladero.veratag.opencms.persistence;

import java.sql.*;
import java.time.*;
import java.util.Optional;
import java.util.OptionalInt;

final class SqlValues {
    private SqlValues() {}

    static void text(PreparedStatement p, int index, Optional<String> value) throws SQLException {
        if (value.isPresent()) p.setString(index, value.get());
        else p.setNull(index, Types.VARCHAR);
    }

    static Optional<String> text(ResultSet r, String name) throws SQLException {
        return Optional.ofNullable(r.getString(name));
    }

    static void bool(PreparedStatement p, int index, Optional<Boolean> value) throws SQLException {
        if (value.isPresent()) p.setBoolean(index, value.get());
        else p.setNull(index, Types.BOOLEAN);
    }

    static Optional<Boolean> bool(ResultSet r, String name) throws SQLException {
        boolean v = r.getBoolean(name);
        return r.wasNull() ? Optional.empty() : Optional.of(v);
    }

    static void instant(PreparedStatement p, int index, Optional<Instant> value)
            throws SQLException {
        if (value.isPresent()) p.setObject(index, value.get().atOffset(ZoneOffset.UTC));
        else p.setNull(index, Types.TIMESTAMP_WITH_TIMEZONE);
    }

    static Optional<Instant> instant(ResultSet r, String name) throws SQLException {
        return Optional.ofNullable(r.getObject(name, OffsetDateTime.class))
                .map(OffsetDateTime::toInstant);
    }

    static void integer(PreparedStatement p, int index, OptionalInt value) throws SQLException {
        if (value.isPresent()) p.setInt(index, value.getAsInt());
        else p.setNull(index, Types.INTEGER);
    }

    static OptionalInt integer(ResultSet r, String name) throws SQLException {
        int v = r.getInt(name);
        return r.wasNull() ? OptionalInt.empty() : OptionalInt.of(v);
    }
}
