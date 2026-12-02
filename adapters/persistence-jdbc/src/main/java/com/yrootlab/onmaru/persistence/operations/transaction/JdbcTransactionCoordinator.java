package com.yrootlab.onmaru.persistence.operations.transaction;

import com.yrootlab.onmaru.operations.transaction.ConnectionScope;
import com.yrootlab.onmaru.operations.transaction.TransactionCoordinator;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;

/** Owns the single JDBC connection used by application facades. */
public final class JdbcTransactionCoordinator implements TransactionCoordinator {
    private final DataSource dataSource;
    public JdbcTransactionCoordinator(DataSource dataSource) { this.dataSource = dataSource; }

    @Override
    public <T> T inTransaction(java.util.function.Function<ConnectionScope, T> work) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var callbacks = new ArrayList<Runnable>();
                ConnectionScope scope = new ConnectionScope() {
                    @Override public <R> R execute(java.util.function.Function<java.sql.Connection, R> callback) {
                        return callback.apply(connection);
                    }
                    @Override public void afterCommit(Runnable callback) { callbacks.add(callback); }
                };
                T result = work.apply(scope);
                connection.commit();
                callbacks.forEach(Runnable::run);
                return result;
            } catch (RuntimeException | Error failure) {
                try { connection.rollback(); } catch (SQLException suppressed) { failure.addSuppressed(suppressed); }
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("shared journey transaction failed", failure);
        }
    }
}
