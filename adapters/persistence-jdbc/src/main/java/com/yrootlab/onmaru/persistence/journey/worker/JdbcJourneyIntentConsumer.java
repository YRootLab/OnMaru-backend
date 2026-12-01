package com.yrootlab.onmaru.persistence.journey.worker;

import com.yrootlab.onmaru.journey.worker.JourneyIntentConsumer;
import com.yrootlab.onmaru.journey.worker.JourneyTransactionContext;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** JDBC V067/V069 intent consumer; each operation is one atomic connection transaction. */
public final class JdbcJourneyIntentConsumer implements JourneyIntentConsumer {
    private final DataSource dataSource;
    private final Clock clock;
    private final JdbcJourneyWorkerQueue queue;
    public JdbcJourneyIntentConsumer(DataSource dataSource, Clock clock) {
        this.dataSource = dataSource; this.clock = clock; this.queue = new JdbcJourneyWorkerQueue(dataSource, clock);
    }
    @Override public UUID acquireAndCreateRun(UUID intentId, String owner) {
        try (var c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                var now = clock.instant();
                if (!queue.acquire(c, intentId, owner, now, now.plus(Duration.ofMinutes(2)))) { c.rollback(); return null; }
                var run = queue.consumeAndCreateRun(c, intentId, owner);
                c.commit(); return run;
            } catch (RuntimeException | SQLException e) {
                try { c.rollback(); } catch (SQLException suppressed) { e.addSuppressed(suppressed); }
                if (e instanceof RuntimeException x) throw x;
                throw new IllegalStateException("intent consume failed", e);
            }
        } catch (SQLException e) { throw new IllegalStateException("intent consume failed", e); }
    }
    @Override public UUID consumeAndCreateRun(UUID intentId, String owner, JourneyTransactionContext context) {
        return context.execute(c -> {
            try {
                var now = clock.instant();
                if (!queue.acquire(c, intentId, owner, now, now.plus(Duration.ofMinutes(2)))) {
                    try (var q = c.prepareStatement("SELECT run_id FROM onmaru.journey_queue_intents WHERE id=? AND state='CONSUMED'")) {
                        q.setObject(1, intentId);
                        try (var r = q.executeQuery()) { return r.next() ? r.getObject(1, UUID.class) : null; }
                    }
                }
                return queue.consumeAndCreateRun(c, intentId, owner);
            } catch (SQLException e) { throw new IllegalStateException("intent consume failed", e); }
        });
    }
    @Override public boolean heartbeat(UUID intentId, String owner) {
        try (var c = dataSource.getConnection()) {
            return queue.heartbeat(c, intentId, owner, clock.instant().plus(Duration.ofMinutes(2)));
        } catch (SQLException e) { throw new IllegalStateException("intent heartbeat failed", e); }
    }
    @Override public boolean fail(UUID intentId, String owner) {
        try (var c = dataSource.getConnection()) {
            return queue.fail(c, intentId, owner);
        } catch (SQLException e) { throw new IllegalStateException("intent failure failed", e); }
    }
}
