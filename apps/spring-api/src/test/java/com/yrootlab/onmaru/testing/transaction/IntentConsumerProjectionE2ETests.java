package com.yrootlab.onmaru.testing.transaction;

import com.yrootlab.onmaru.journey.worker.JourneyIntentConsumer;
import com.yrootlab.onmaru.operations.credit.JourneyRunCreditProjectionReader;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyWorkerQueue;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IntentConsumerProjectionE2ETests {
    @Test
    void consumesV069IntentAndReadsCreditProjectionFromSameFixtureDatasource() throws Exception {
        try (AnnotationConfigApplicationContext context = SharedTransactionFixtureFactory.open()) {
            DataSource dataSource = context.getBean(DataSource.class);
            JdbcJourneyWorkerQueue queue = context.getBean(JdbcJourneyWorkerQueue.class);
            JourneyIntentConsumer consumer = context.getBean(JourneyIntentConsumer.class);
            JourneyRunCreditProjectionReader projection = context.getBean(JourneyRunCreditProjectionReader.class);
            JourneyCreditTransactionCoordinator credits = context.getBean(JourneyCreditTransactionCoordinator.class);
            UUID guestId = UUID.randomUUID();
            UUID explorationId = UUID.randomUUID();
            UUID intentId = UUID.randomUUID();
            UUID ledgerId = UUID.randomUUID();
            String memberId = "fixture-member-" + UUID.randomUUID();
            Instant now = Instant.now();

            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (var s = connection.createStatement()) {
                    s.executeUpdate("DELETE FROM onmaru.journey_queue_intents");
                    s.executeUpdate("DELETE FROM onmaru.discovery_runs");
                    s.executeUpdate("DELETE FROM onmaru.discovery_explorations");
                    s.executeUpdate("DELETE FROM onmaru.identity_guests");
                    s.executeUpdate("DELETE FROM onmaru.journey_ai_credit_ledger");
                    s.executeUpdate("DELETE FROM onmaru.journey_ai_credit_period");
                }
                try (var s = connection.prepareStatement("INSERT INTO onmaru.identity_guests(id,token_hash,expires_at) VALUES (?,?,?)")) {
                    s.setObject(1, guestId); s.setString(2, UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")); s.setObject(3, now.plusSeconds(3600).atOffset(ZoneOffset.UTC)); s.executeUpdate();
                }
                try (var s = connection.prepareStatement("INSERT INTO onmaru.discovery_explorations(id,owner_guest_id,state_version,pinned_refs,excluded_refs,created_at,updated_at) VALUES (?,?,0,'[]','[]',?,?)")) {
                    s.setObject(1, explorationId); s.setObject(2, guestId); s.setObject(3, now.atOffset(ZoneOffset.UTC)); s.setObject(4, now.atOffset(ZoneOffset.UTC)); s.executeUpdate();
                }
                try (var s = connection.prepareStatement("INSERT INTO onmaru.journey_ai_credit_period(member_id,period) VALUES (?,?)")) {
                    s.setString(1, memberId); s.setObject(2, LocalDate.now()); s.executeUpdate();
                }
                try (var s = connection.prepareStatement("INSERT INTO onmaru.journey_ai_credit_ledger(id,member_id,period,request_id,idempotency_key,state) VALUES (?,?,?,?,?,'RESERVED')")) {
                    s.setObject(1, ledgerId); s.setString(2, memberId); s.setObject(3, LocalDate.now()); s.setString(4, "request-" + intentId); s.setString(5, "key-" + intentId); s.executeUpdate();
                }
                queue.enqueue(connection, intentId, memberId, "request-" + intentId, "key-" + intentId, ledgerId,
                        new JdbcJourneyWorkerQueue.RunPayload(explorationId, "guest:" + guestId, 0, now, now.plusSeconds(600), 1, "fixture", "hash-" + intentId));
                connection.commit();
            }

            UUID runId = consumer.acquireAndCreateRun(intentId, "fixture-worker");
            assertThat(runId).isNotNull();
            // A retry after the worker already consumed the intent must be a no-op,
            // never create a second billable run.
            assertThat(consumer.acquireAndCreateRun(intentId, "retry-worker")).isNull();
            try (var connection = dataSource.getConnection();
                 var statement = connection.prepareStatement(
                         "SELECT count(*) FROM onmaru.discovery_runs WHERE id=?")) {
                statement.setObject(1, runId);
                try (var rows = statement.executeQuery()) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getInt(1)).isEqualTo(1);
                }
            }
            var creditProjection = projection.findByRunId(runId).orElseThrow();
            assertThat(creditProjection.runId()).isEqualTo(runId);
            assertThat(creditProjection.remainingMonthlyCredits()).isEqualTo(20);
            assertThat(projection.findByRunId(UUID.randomUUID())).isEmpty();

            var reservation = new JourneyCreditTransactionCoordinator.AdmissionCreditReservation(
                    UUID.randomUUID(), ledgerId, memberId, "request-" + intentId);
            credits.commit(reservation, true);
            credits.commit(reservation, true);
            try (var connection = dataSource.getConnection();
                 var statement = connection.prepareStatement(
                         "SELECT state FROM onmaru.journey_ai_credit_ledger WHERE id=?")) {
                statement.setObject(1, ledgerId);
                try (var rows = statement.executeQuery()) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEqualTo("CHARGED");
                }
            }
        }
    }
}
