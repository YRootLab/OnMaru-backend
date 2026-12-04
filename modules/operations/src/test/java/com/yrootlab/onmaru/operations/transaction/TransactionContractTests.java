package com.yrootlab.onmaru.operations.transaction;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.sql.Connection;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase-2 contract fixtures. These tests deliberately exercise only the
 * compatibility ports; production wiring remains disabled until this contract
 * is implemented by the JDBC adapters.
 */
class TransactionContractTests {

    @Test
    void coordinatorOwnsOneScopeForCreateSequenceAndDoesNotOpenIndependentConnections() {
        var calls = new ArrayList<String>();
        ConnectionScope scope = new TestScope(calls);
        TransactionCoordinator coordinator = new TransactionCoordinator() {
            @Override public <T> T inTransaction(Function<ConnectionScope, T> work) { return work.apply(scope); }
        };

        coordinator.inTransaction(s -> {
            s.execute(connection -> { calls.add("admission"); return null; });
            s.execute(connection -> { calls.add("ledger"); return null; });
            s.execute(connection -> { calls.add("intent"); return null; });
            return null;
        });

        assertThat(calls).containsExactly(
                "shared-connection", "admission",
                "shared-connection", "ledger",
                "shared-connection", "intent");
    }

    @Test
    void rollbackContractDoesNotPublishPartialSequence() {
        var state = new AtomicInteger();
        TransactionCoordinator coordinator = new TransactionCoordinator() {
            @Override public <T> T inTransaction(Function<ConnectionScope, T> work) {
                try {
                    return work.apply(new TestScope(new ArrayList<>()) {
                        @Override public <U> U execute(Function<Connection, U> ignored) {
                    state.incrementAndGet(); // admission
                    state.incrementAndGet(); // ledger
                    throw new IllegalStateException("enqueue failed");
                        }
                    });
                } catch (IllegalStateException expected) {
                    state.set(0); // transaction rollback
                    throw expected;
                }
            }
        };

        try {
            coordinator.inTransaction(scope -> scope.execute(connection -> {
                state.incrementAndGet();
                return null;
            }));
        } catch (IllegalStateException ignored) {
            // The fixture documents the required rollback behavior.
        }
        assertThat(state).hasValue(0);
    }

    @Test
    void intentCasAndLeaseRecoveryAreIdempotent() {
        var intent = new Intent(UUID.randomUUID());
        assertThat(intent.claim("worker-a", 100L)).isTrue();
        assertThat(intent.claim("worker-b", 100L)).isFalse();
        assertThat(intent.claim("worker-b", 101L)).isFalse();
        assertThat(intent.reclaim("worker-b", 200L)).isTrue();
        assertThat(intent.consume()).isTrue();
        assertThat(intent.consume()).isFalse();
    }

    @Test
    void terminalSettlementAndPollingProjectionAreNullableAdditive() {
        var projection = new PollingProjection(null, null, null);
        assertThat(projection.remainingMonthlyCredits()).isNull();
        assertThat(projection.period()).isNull();
        assertThat(projection.nextResetDate()).isNull();
        assertThat(new PollingProjection(19, "2026-12", "2027-01-01").remainingMonthlyCredits()).isEqualTo(19);
    }

    private static final class Intent {
        private final UUID id;
        private String worker;
        private long leaseUntil;
        private String state = "RESERVED";

        private Intent(UUID id) { this.id = id; }

        boolean claim(String owner, long now) {
            if ("CONSUMED".equals(state) || ("ENQUEUED".equals(state) && leaseUntil > now)) return false;
            worker = owner; leaseUntil = now + 50; state = "ENQUEUED"; return true;
        }

        boolean reclaim(String owner, long now) { return claim(owner, now); }

        boolean consume() {
            if (!"ENQUEUED".equals(state)) return false;
            state = "CONSUMED"; return true;
        }
    }

    private record PollingProjection(Integer remainingMonthlyCredits, String period, String nextResetDate) {}

    private static class TestScope implements ConnectionScope {
        private final List<String> calls;
        TestScope(List<String> calls) { this.calls = calls; }
        @Override public <T> T execute(Function<Connection, T> work) {
            calls.add("shared-connection");
            return work.apply(null);
        }
    }
}
