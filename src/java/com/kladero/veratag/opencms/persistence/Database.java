package com.kladero.veratag.opencms.persistence;

import com.kladero.veratag.opencms.model.ModelFailure;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.locks.ReentrantLock;
import org.h2.Driver;

public final class Database implements AutoCloseable {
    private final Connection owner;
    private final ReentrantLock lock = new ReentrantLock(true);

    public Database(Path directory) {
        try {
            owner =
                    Objects.requireNonNull(
                            new Driver()
                                    .connect(
                                            "jdbc:h2:file:"
                                                    + directory.resolve("veratag").toAbsolutePath()
                                                    + ";DB_CLOSE_ON_EXIT=FALSE;AUTO_SERVER=FALSE",
                                            new Properties()));
            owner.setAutoCommit(false);
        } catch (SQLException failure) {
            throw failure(failure);
        }
    }

    private static ModelFailure failure(SQLException failure) {
        return new ModelFailure(
                "persistence_failure", 500, "Module database operation failed.", failure);
    }

    public <T> T transaction(TransactionWork<T> work) {
        lock.lock();
        try {
            try {
                T result = work.apply(owner);
                owner.commit();
                return result;
            } catch (SQLException failure) {
                rollback(failure);
                throw failure(failure);
            } catch (RuntimeException failure) {
                rollback(failure);
                throw failure;
            }
        } finally {
            lock.unlock();
        }
    }

    private void rollback(Exception failure) {
        try {
            owner.rollback();
        } catch (SQLException rollback) {
            failure.addSuppressed(rollback);
        }
    }

    public <T> T read(TransactionWork<T> work) {
        return transaction(work);
    }

    @Override
    public void close() {
        lock.lock();
        try {
            owner.close();
        } catch (SQLException e) {
            throw failure(e);
        } finally {
            lock.unlock();
        }
    }
}
