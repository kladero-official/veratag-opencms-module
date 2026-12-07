package com.kladero.veratag.opencms.persistence;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface TransactionWork<T> {
    T apply(Connection connection) throws SQLException;
}
