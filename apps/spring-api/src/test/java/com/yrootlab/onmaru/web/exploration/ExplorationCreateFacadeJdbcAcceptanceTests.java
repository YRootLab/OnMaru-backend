package com.yrootlab.onmaru.web.exploration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.actions.JourneyActionService;
import com.yrootlab.onmaru.journey.exploration.ExplorationActor;
import com.yrootlab.onmaru.journey.exploration.ExplorationService;
import com.yrootlab.onmaru.journey.exploration.InMemoryExplorationRunDispatcher;
import com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore;
import com.yrootlab.onmaru.persistence.operations.admission.JdbcAdmissionStore;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.persistence.operations.transaction.JdbcTransactionCoordinator;
import com.yrootlab.onmaru.operations.admission.*;
import com.yrootlab.onmaru.testing.transaction.SharedTransactionFixtureFactory;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Real facade-to-JDBC transaction acceptance; no mocks or reflective seam access. */
class ExplorationCreateFacadeJdbcAcceptanceTests {
    private static final String QUERY = "odii travel";
    @Test
    void createCommitsExplorationAdmissionLedgerAndIntentAndDispatchesAfterCommit() throws Exception {
        try (AnnotationConfigApplicationContext context = SharedTransactionFixtureFactory.open()) {
            DataSource ds = context.getBean(DataSource.class);
            UUID member = UUID.randomUUID();
            try (Connection c = ds.getConnection(); var s = c.prepareStatement(
                    "INSERT INTO onmaru.identity_members(id,status,created_at) VALUES (?, 'ACTIVE', now())")) {
                s.setObject(1, member); s.executeUpdate();
            }
            var clock = Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), java.time.ZoneOffset.UTC);
            var store = new JdbcExplorationStore(ds, new ObjectMapper());
            var dispatcher = new InMemoryExplorationRunDispatcher();
            var service = new ExplorationService(store, dispatcher, clock, (a, s) -> s.owner().equals(a),
                    com.yrootlab.onmaru.journey.events.JourneyRunEventSink.noop(),
                    new JourneyActionService(clock, ignored -> true));
            var policy = new AdmissionPolicy(Duration.ofDays(1), List.of(
                    new OperationBudget("journey.ai", SubjectType.MEMBER, 20, Duration.ofDays(1), 1)));
            var quota = new JourneyAiTestQuotaProperties();
            quota.setStart(Instant.parse("2020-01-01T00:00:00Z"));
            quota.setEnd(Instant.parse("2030-01-01T00:00:00Z"));
            quota.setLimit(20);
            var facade = new ExplorationCreateFacade(service, new JdbcTransactionCoordinator(ds),
                    new JdbcJourneyCreditTransactionCoordinator(ds, clock), new AdmissionService(new JdbcAdmissionStore(ds), clock),
                    new JourneyAiAdmissionPolicyResolver(policy, quota), clock);

            var snapshot = facade.create(ExplorationActor.member(member),
                    new com.yrootlab.onmaru.journey.exploration.CreateExplorationCommand(QUERY, "ko-KR", "seoul"),
                    "request-acceptance", "idempotency-acceptance", null);
            assertThat(snapshot.run()).isNotNull();
            assertThat(dispatcher.dispatchCount()).isEqualTo(1);
            try (Connection c = ds.getConnection(); var q = c.prepareStatement("""
                    SELECT (SELECT count(*) FROM onmaru.discovery_explorations WHERE id=?),
                           (SELECT count(*) FROM onmaru.discovery_runs WHERE id=?),
                           (SELECT count(*) FROM onmaru.journey_queue_intents WHERE idempotency_key=?),
                           (SELECT count(*) FROM onmaru.operations_admission_reservations WHERE run_id=? AND settled_at IS NULL),
                           (SELECT count(*) FROM onmaru.journey_ai_credit_ledger WHERE idempotency_key=? AND state='RESERVED')
                    """)) {
                q.setObject(1, snapshot.explorationId()); q.setObject(2, snapshot.run().id());
                q.setString(3, "idempotency-acceptance"); q.setObject(4, snapshot.run().id()); q.setString(5, "idempotency-acceptance");
                try (var rows = q.executeQuery()) { assertThat(rows.next()).isTrue(); for (int i=1;i<=5;i++) assertThat(rows.getInt(i)).isEqualTo(1); }
            }
        }
    }

    @Test
    void invalidQueuePayloadRollsBackAllFacadeWritesAndDoesNotDispatch() throws Exception {
        try (AnnotationConfigApplicationContext context = SharedTransactionFixtureFactory.open()) {
            DataSource ds = context.getBean(DataSource.class);
            UUID member = UUID.randomUUID();
            try (Connection c = ds.getConnection(); var s = c.prepareStatement(
                    "INSERT INTO onmaru.identity_members(id,status,created_at) VALUES (?, 'ACTIVE', now())")) {
                s.setObject(1, member); s.executeUpdate();
            }
            var clock = Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), java.time.ZoneOffset.UTC);
            var dispatcher = new InMemoryExplorationRunDispatcher();
            var service = new ExplorationService(new JdbcExplorationStore(ds, new ObjectMapper()), dispatcher, clock,
                    (a, s) -> s.owner().equals(a),
                    com.yrootlab.onmaru.journey.events.JourneyRunEventSink.noop(),
                    new JourneyActionService(clock, ignored -> true));
            var policy = new AdmissionPolicy(Duration.ofDays(1), List.of(
                    new OperationBudget("journey.ai", SubjectType.MEMBER, 20, Duration.ofDays(1), 1)));
            var quota = new JourneyAiTestQuotaProperties();
            quota.setStart(Instant.parse("2020-01-01T00:00:00Z")); quota.setEnd(Instant.parse("2030-01-01T00:00:00Z")); quota.setLimit(20);
            var facade = new ExplorationCreateFacade(service, new JdbcTransactionCoordinator(ds),
                    new JdbcJourneyCreditTransactionCoordinator(ds, clock), new AdmissionService(new JdbcAdmissionStore(ds), clock),
                    new JourneyAiAdmissionPolicyResolver(policy, quota), clock);
            String tooLong = "x".repeat(129);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> facade.create(ExplorationActor.member(member),
                    new com.yrootlab.onmaru.journey.exploration.CreateExplorationCommand(QUERY, "ko-KR", "seoul"),
                    tooLong, "rollback-key", null)).isInstanceOf(RuntimeException.class);
            assertThat(dispatcher.dispatchCount()).isZero();
            try (Connection c = ds.getConnection(); var q = c.prepareStatement("""
                    SELECT (SELECT count(*) FROM onmaru.discovery_explorations WHERE owner_member_id=?),
                           (SELECT count(*) FROM onmaru.discovery_runs r JOIN onmaru.discovery_explorations e ON e.id=r.exploration_id WHERE e.owner_member_id=?),
                           (SELECT count(*) FROM onmaru.operations_admission_reservations WHERE request_id=?),
                           (SELECT count(*) FROM onmaru.journey_ai_credit_ledger WHERE idempotency_key=?),
                           (SELECT count(*) FROM onmaru.journey_queue_intents WHERE idempotency_key=?)
                    """)) {
                q.setObject(1, member); q.setObject(2, member); q.setString(3, tooLong); q.setString(4, "rollback-key"); q.setString(5, "rollback-key");
                try (var rows = q.executeQuery()) { assertThat(rows.next()).isTrue(); for (int i=1;i<=5;i++) assertThat(rows.getInt(i)).isZero(); }
            }
        }
    }

    @Test
    void exhaustedMonthlyCreditRejectsBeforeDurableRunOrIntent() throws Exception {
        try (AnnotationConfigApplicationContext context = SharedTransactionFixtureFactory.open()) {
            DataSource ds = context.getBean(DataSource.class); UUID member = UUID.randomUUID();
            try (Connection c = ds.getConnection(); var s = c.prepareStatement("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES (?, 'ACTIVE', now())")) { s.setObject(1, member); s.executeUpdate(); }
            var clock = Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), java.time.ZoneOffset.UTC);
            try (Connection c = ds.getConnection(); var p = c.prepareStatement("INSERT INTO onmaru.journey_ai_credit_period(member_id,period,charged_count,reserved_count) VALUES (?,?,20,0)")) { p.setObject(1, member); p.setObject(2, java.time.LocalDate.now(clock).withDayOfMonth(1)); p.executeUpdate(); }
            var dispatcher = new InMemoryExplorationRunDispatcher();
            var service = new ExplorationService(new JdbcExplorationStore(ds, new ObjectMapper()), dispatcher, clock, (a,s)->s.owner().equals(a), com.yrootlab.onmaru.journey.events.JourneyRunEventSink.noop(), new JourneyActionService(clock, ignored->true));
            var policy = new AdmissionPolicy(Duration.ofDays(1), List.of(new OperationBudget("journey.ai", SubjectType.MEMBER, 20, Duration.ofDays(1), 1)));
            var quota = new JourneyAiTestQuotaProperties(); quota.setStart(Instant.parse("2020-01-01T00:00:00Z")); quota.setEnd(Instant.parse("2030-01-01T00:00:00Z")); quota.setLimit(20);
            var facade = new ExplorationCreateFacade(service, new JdbcTransactionCoordinator(ds), new JdbcJourneyCreditTransactionCoordinator(ds, clock), new AdmissionService(new JdbcAdmissionStore(ds), clock), new JourneyAiAdmissionPolicyResolver(policy, quota), clock);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> facade.create(ExplorationActor.member(member), new com.yrootlab.onmaru.journey.exploration.CreateExplorationCommand(QUERY, "ko-KR", "seoul"), "credit-exhausted-request", "credit-exhausted-key", null)).isInstanceOf(RuntimeException.class);
            assertThat(dispatcher.dispatchCount()).isZero();
            try (Connection c = ds.getConnection(); var q = c.prepareStatement("SELECT count(*) FROM onmaru.discovery_explorations WHERE owner_member_id=?")) { q.setObject(1, member); try (var rows=q.executeQuery()) { assertThat(rows.next()).isTrue(); assertThat(rows.getInt(1)).isZero(); } }
        }
    }

    @Test
    void activeAdmissionLimitRejectsBeforeCreatingAnyDurableRows() throws Exception {
        try (AnnotationConfigApplicationContext context = SharedTransactionFixtureFactory.open()) {
            DataSource ds = context.getBean(DataSource.class); UUID member = UUID.randomUUID();
            try (Connection c = ds.getConnection(); var s = c.prepareStatement("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES (?, 'ACTIVE', now())")) { s.setObject(1, member); s.executeUpdate(); }
            var clock = Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), java.time.ZoneOffset.UTC);
            var policy = new AdmissionPolicy(Duration.ofDays(1), List.of(new OperationBudget("journey.ai", SubjectType.MEMBER, 20, Duration.ofDays(1), 1)));
            var admission = new AdmissionService(new JdbcAdmissionStore(ds), clock);
            var subject = new AdmissionSubject(SubjectType.MEMBER, member.toString());
            assertThat(admission.reserve(new AdmissionRequest("journey.ai", subject), policy, UUID.randomUUID()).allowed()).isTrue();
            var dispatcher = new InMemoryExplorationRunDispatcher();
            var service = new ExplorationService(new JdbcExplorationStore(ds, new ObjectMapper()), dispatcher, clock, (a,s)->s.owner().equals(a), com.yrootlab.onmaru.journey.events.JourneyRunEventSink.noop(), new JourneyActionService(clock, ignored->true));
            var quota = new JourneyAiTestQuotaProperties(); quota.setStart(Instant.parse("2020-01-01T00:00:00Z")); quota.setEnd(Instant.parse("2030-01-01T00:00:00Z")); quota.setLimit(20);
            var facade = new ExplorationCreateFacade(service, new JdbcTransactionCoordinator(ds), new JdbcJourneyCreditTransactionCoordinator(ds, clock), admission, new JourneyAiAdmissionPolicyResolver(policy, quota), clock);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> facade.create(ExplorationActor.member(member), new com.yrootlab.onmaru.journey.exploration.CreateExplorationCommand(QUERY, "ko-KR", "seoul"), "active-rejected-request", "active-rejected-key", null)).isInstanceOf(RuntimeException.class);
            assertThat(dispatcher.dispatchCount()).isZero();
            try (Connection c = ds.getConnection(); var q = c.prepareStatement("SELECT count(*) FROM onmaru.discovery_explorations WHERE owner_member_id=?")) { q.setObject(1, member); try (var rows=q.executeQuery()) { assertThat(rows.next()).isTrue(); assertThat(rows.getInt(1)).isZero(); } }
        }
    }
}
