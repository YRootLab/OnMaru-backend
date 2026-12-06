package com.yrootlab.onmaru.persistence.operations.admission;

import com.yrootlab.onmaru.operations.admission.AdmissionDecision;
import com.yrootlab.onmaru.operations.admission.AdmissionRejectionReason;
import com.yrootlab.onmaru.operations.admission.AdmissionScope;
import com.yrootlab.onmaru.operations.admission.AdmissionStore;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public final class JdbcAdmissionStore implements AdmissionStore {

    private final DataSource dataSource;

    public JdbcAdmissionStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Links the existing #891 reservation to one monthly ledger row; unique DB indexes make retries safe. */
    public void linkMonthlyLedger(java.util.UUID reservationId, java.util.UUID monthlyLedgerId, String requestId) {
        try (var c = dataSource.getConnection()) {
            linkMonthlyLedger(c, reservationId, monthlyLedgerId, requestId);
        } catch (SQLException e) {
            throw databaseFailure(e);
        }
    }

    /** Connection-aware core; caller owns commit/rollback. */
    public void linkMonthlyLedger(Connection connection, java.util.UUID reservationId,
                                  java.util.UUID monthlyLedgerId, String requestId) throws SQLException {
        try (var s = connection.prepareStatement("""
                UPDATE onmaru.operations_admission_reservations
                   SET monthly_ledger_id = ?, request_id = ?
                 WHERE id = ? AND settled_at IS NULL
                """)) {
            s.setObject(1, monthlyLedgerId); s.setString(2, requestId); s.setObject(3, reservationId);
            if (s.executeUpdate() == 0) throw new IllegalStateException("admission reservation is missing or settled");
        }
    }

    @Override
    public AdmissionDecision tryConsume(
            AdmissionScope scope,
            Instant windowStart,
            int limit,
            Duration retryAfter
    ) {
        var scopeKey = scopeKey(scope);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ensureCounterRow(connection, scopeKey, windowStart);
                var counter = lockCounter(connection, scopeKey);
                var consumed = counter.windowStart().equals(windowStart) ? counter.consumed() : 0;
                var activeCount = counter.activeCount();
                var nextConsumed = consumed;
                AdmissionDecision decision;
                if (consumed >= limit) {
                    decision = AdmissionDecision.rejected(retryAfter);
                } else {
                    nextConsumed = consumed + 1;
                    decision = AdmissionDecision.allow();
                }
                updateCounter(connection, scopeKey, windowStart, nextConsumed, activeCount);
                insertAudit(connection, scope, scopeKey, windowStart, limit, nextConsumed, activeCount, decision);
                connection.commit();
                return decision;
            } catch (RuntimeException | SQLException exception) {
                connection.rollback();
                if (exception instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw databaseFailure((SQLException) exception);
            }
        } catch (SQLException exception) {
            throw databaseFailure(exception);
        }
    }

    @Override
    public AdmissionDecision tryStart(
            AdmissionScope scope,
            Instant windowStart,
            int limit,
            int activeLimit,
            Duration retryAfter,
            Duration activeRetryAfter
    ) {
        return reserveCounter(scope, windowStart, limit, activeLimit, retryAfter, activeRetryAfter, null);
    }

    @Override
    public AdmissionDecision reserve(AdmissionScope scope, Instant windowStart, int limit, int activeLimit,
            Duration retryAfter, Duration activeRetryAfter, java.util.UUID id) {
        return reserveCounter(scope, windowStart, limit, activeLimit, retryAfter, activeRetryAfter, id);
    }

    @Override
    public AdmissionDecision reserve(ConnectionScope owner, AdmissionScope scope, Instant windowStart,
            int limit, int activeLimit, Duration retryAfter, Duration activeRetryAfter, java.util.UUID id) {
        return owner.execute(connection -> reserveCounter(connection, scope, windowStart, limit, activeLimit,
                retryAfter, activeRetryAfter, id));
    }

    private AdmissionDecision reserveCounter(AdmissionScope scope, Instant windowStart, int limit, int activeLimit,
            Duration retryAfter, Duration activeRetryAfter, java.util.UUID id) {
        var scopeKey = scopeKey(scope);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ensureCounterRow(connection, scopeKey, windowStart);
                var counter = lockCounter(connection, scopeKey);
                var consumed = counter.windowStart().equals(windowStart) ? counter.consumed() : 0;
                var activeCount = counter.activeCount();
                var nextConsumed = consumed;
                var nextActiveCount = activeCount;
                AdmissionDecision decision;
                if (consumed >= limit) {
                    decision = AdmissionDecision.rejected(retryAfter);
                } else if (activeLimit > 0 && activeCount >= activeLimit) {
                    decision = AdmissionDecision.rejected(activeRetryAfter, AdmissionRejectionReason.ACTIVE_LIMIT);
                } else {
                    nextConsumed = consumed + 1;
                    nextActiveCount = activeCount + (activeLimit > 0 ? 1 : 0);
                    decision = AdmissionDecision.allow();
                }
                if (id != null && decision.allowed()) {
                    try (var statement = connection.prepareStatement("""
                            INSERT INTO onmaru.operations_admission_reservations
                                (id, scope_key, window_start, active_slot, run_id)
                            VALUES (?, ?, ?, ?, ?)
                            """)) {
                        statement.setObject(1, id);
                        statement.setString(2, scopeKey);
                        statement.setObject(3, utc(windowStart));
                        statement.setBoolean(4, activeLimit > 0);
                        statement.setObject(5, id);
                        statement.executeUpdate();
                    }
                }
                updateCounter(connection, scopeKey, windowStart, nextConsumed, nextActiveCount);
                insertAudit(connection, scope, scopeKey, windowStart, limit, nextConsumed, nextActiveCount, decision);
                connection.commit();
                return decision;
            } catch (RuntimeException | SQLException exception) {
                connection.rollback();
                if (exception instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw databaseFailure((SQLException) exception);
            }
        } catch (SQLException exception) {
            throw databaseFailure(exception);
        }
    }

    private AdmissionDecision reserveCounter(Connection connection, AdmissionScope scope, Instant windowStart,
            int limit, int activeLimit, Duration retryAfter, Duration activeRetryAfter, java.util.UUID id) {
        try {
            var scopeKey = scopeKey(scope);
            ensureCounterRow(connection, scopeKey, windowStart);
            var counter = lockCounter(connection, scopeKey);
            var consumed = counter.windowStart().equals(windowStart) ? counter.consumed() : 0;
            var activeCount = counter.activeCount();
            AdmissionDecision decision;
            int nextConsumed = consumed;
            int nextActive = activeCount;
            if (consumed >= limit) decision = AdmissionDecision.rejected(retryAfter);
            else if (activeLimit > 0 && activeCount >= activeLimit)
                decision = AdmissionDecision.rejected(activeRetryAfter, AdmissionRejectionReason.ACTIVE_LIMIT);
            else {
                nextConsumed++;
                nextActive += activeLimit > 0 ? 1 : 0;
                decision = AdmissionDecision.allow();
            }
            if (id != null && decision.allowed()) {
                try (var statement = connection.prepareStatement("""
                        INSERT INTO onmaru.operations_admission_reservations
                            (id, scope_key, window_start, active_slot, run_id)
                        VALUES (?, ?, ?, ?, ?)
                        """)) {
                    statement.setObject(1, id); statement.setString(2, scopeKey);
                    statement.setObject(3, utc(windowStart)); statement.setBoolean(4, activeLimit > 0);
                    statement.setObject(5, id); statement.executeUpdate();
                }
            }
            updateCounter(connection, scopeKey, windowStart, nextConsumed, nextActive);
            insertAudit(connection, scope, scopeKey, windowStart, limit, nextConsumed, nextActive, decision);
            return decision;
        } catch (SQLException e) { throw databaseFailure(e); }
    }

    @Override
    public void releaseActive(AdmissionScope scope) {
        var scopeKey = scopeKey(scope);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                var existing = findAndLockCounter(connection, scopeKey);
                if (existing != null && existing.activeCount() > 0) {
                    updateCounter(
                            connection,
                            scopeKey,
                            existing.windowStart(),
                            existing.consumed(),
                            existing.activeCount() - 1);
                }
                connection.commit();
            } catch (RuntimeException | SQLException exception) {
                connection.rollback();
                if (exception instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                throw databaseFailure((SQLException) exception);
            }
        } catch (SQLException exception) {
            throw databaseFailure(exception);
        }
    }

    @Override
    public boolean settle(java.util.UUID id, boolean refund) {
        return settleMatching("id", id, refund, false);
    }

    @Override
    public boolean settleRun(java.util.UUID runId, boolean refund) {
        return settleMatching("run_id", runId, refund, false);
    }

    @Override
    public int refundExpiredReservations() {
        var ids = new java.util.ArrayList<java.util.UUID>();
        try (var c = dataSource.getConnection(); var s = c.prepareStatement("""
                SELECT a.id FROM onmaru.operations_admission_reservations a
                WHERE a.settled_at IS NULL AND a.expires_at <= clock_timestamp()
                  AND NOT EXISTS (SELECT 1 FROM onmaru.discovery_runs r WHERE r.id = a.run_id)
                ORDER BY a.created_at LIMIT 100
                """); var rows = s.executeQuery()) {
            while (rows.next()) ids.add(rows.getObject(1, java.util.UUID.class));
        } catch (SQLException e) { throw databaseFailure(e); }
        int settled = 0;
        for (var id : ids) if (settleMatching("id", id, true, true)) settled++;
        return settled;
    }

    private boolean settleMatching(String column, java.util.UUID id, boolean refund, boolean orphan) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String scopeKey;
                Instant window;
                boolean active;
                java.util.UUID reservation;
                try (var statement = connection.prepareStatement("SELECT id, scope_key, window_start, active_slot, refund_eligible, expires_at, run_id FROM onmaru.operations_admission_reservations WHERE "
                        + column + " = ? AND settled_at IS NULL FOR UPDATE")) {
                    statement.setObject(1, id);
                    try (var row = statement.executeQuery()) {
                        if (!row.next()) { connection.commit(); return false; }
                        reservation = row.getObject("id", java.util.UUID.class);
                        scopeKey = row.getString("scope_key");
                        window = row.getObject("window_start", OffsetDateTime.class).toInstant();
                        active = row.getBoolean("active_slot");
                        refund = refund && row.getBoolean("refund_eligible");
                        if (orphan) {
                            if (!expired(connection, reservation)) {
                                connection.commit(); return false;
                            }
                            try (var exists = connection.prepareStatement("SELECT 1 FROM onmaru.discovery_runs WHERE id = ?")) {
                                exists.setObject(1, row.getObject("run_id"));
                                try (var run = exists.executeQuery()) {
                                    if (run.next()) { connection.commit(); return false; }
                                }
                            }
                        }
                    }
                }
                var counter = lockCounter(connection, scopeKey);
                updateCounter(connection, scopeKey, counter.windowStart(),
                        refund && window.equals(counter.windowStart()) ? Math.max(0, counter.consumed() - 1) : counter.consumed(),
                        active ? Math.max(0, counter.activeCount() - 1) : counter.activeCount());
                try (var statement = connection.prepareStatement("""
                        UPDATE onmaru.operations_admission_reservations
                        SET settled_at = now(), refunded = ? WHERE id = ?
                        """)) {
                    statement.setBoolean(1, refund);
                    statement.setObject(2, reservation);
                    statement.executeUpdate();
                }
                connection.commit();
                return true;
            } catch (RuntimeException | SQLException e) {
                connection.rollback();
                if (e instanceof RuntimeException runtime) throw runtime;
                throw databaseFailure((SQLException) e);
            }
        } catch (SQLException e) { throw databaseFailure(e); }
    }

    private boolean expired(Connection connection, java.util.UUID id) throws SQLException {
        try (var s = connection.prepareStatement("SELECT expires_at <= clock_timestamp() FROM onmaru.operations_admission_reservations WHERE id = ?")) {
            s.setObject(1, id);
            try (var r = s.executeQuery()) { return r.next() && r.getBoolean(1); }
        }
    }

    private void ensureCounterRow(Connection connection, String scopeKey, Instant windowStart) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.operations_admission (scope_key, window_start, consumed, active_count)
                VALUES (?, ?, 0, 0)
                ON CONFLICT (scope_key) DO NOTHING
                """)) {
            statement.setString(1, scopeKey);
            statement.setObject(2, utc(windowStart));
            statement.executeUpdate();
        }
    }

    private Counter lockCounter(Connection connection, String scopeKey) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT window_start, consumed, active_count
                FROM onmaru.operations_admission
                WHERE scope_key = ?
                FOR UPDATE
                """)) {
            statement.setString(1, scopeKey);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException("admission counter row was not created");
                }
                return counter(result);
            }
        }
    }

    private Counter findAndLockCounter(Connection connection, String scopeKey) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT window_start, consumed, active_count
                FROM onmaru.operations_admission
                WHERE scope_key = ?
                FOR UPDATE
                """)) {
            statement.setString(1, scopeKey);
            try (var result = statement.executeQuery()) {
                return result.next() ? counter(result) : null;
            }
        }
    }

    private void updateCounter(
            Connection connection,
            String scopeKey,
            Instant windowStart,
            int consumed,
            int activeCount)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE onmaru.operations_admission
                SET window_start = ?, consumed = ?, active_count = ?
                WHERE scope_key = ?
                """)) {
            statement.setObject(1, utc(windowStart));
            statement.setInt(2, consumed);
            statement.setInt(3, activeCount);
            statement.setString(4, scopeKey);
            statement.executeUpdate();
        }
    }

    private void insertAudit(
            Connection connection,
            AdmissionScope scope,
            String scopeKey,
            Instant windowStart,
            int limit,
            int consumedAfter,
            int activeAfter,
            AdmissionDecision decision
    ) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.operations_admission_audit (
                    scope_key, operation, subject_type, window_start, decision, reason,
                    limit_value, consumed_after, active_after, retry_after_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            statement.setString(1, scopeKey);
            statement.setString(2, scope.operation());
            statement.setString(3, scope.subjectType().name());
            statement.setObject(4, utc(windowStart));
            statement.setString(5, decision.allowed() ? "ALLOWED" : "REJECTED");
            statement.setString(6, decision.reason() == null ? null : decision.reason().name());
            statement.setInt(7, limit);
            statement.setInt(8, consumedAfter);
            statement.setInt(9, activeAfter);
            statement.setLong(10, decision.retryAfter().toMillis());
            statement.executeUpdate();
        }
    }

    private Counter counter(ResultSet result) throws SQLException {
        return new Counter(
                result.getObject("window_start", OffsetDateTime.class).toInstant(),
                result.getInt("consumed"),
                result.getInt("active_count"));
    }

    @Override
    public int consumed(AdmissionScope scope, Instant windowStart) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(
                     "SELECT consumed FROM onmaru.operations_admission WHERE scope_key = ? AND window_start = ?")) {
            statement.setString(1, scopeKey(scope));
            statement.setObject(2, utc(windowStart));
            try (var rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException exception) {
            throw databaseFailure(exception);
        }
    }

    private String scopeKey(AdmissionScope scope) {
        return scope.operation() + ":" + scope.subjectType() + ":" + scope.subjectKey();
    }

    private OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private IllegalStateException databaseFailure(SQLException exception) {
        return new IllegalStateException("admission persistence failed", exception);
    }

    private record Counter(Instant windowStart, int consumed, int activeCount) {
    }
}
