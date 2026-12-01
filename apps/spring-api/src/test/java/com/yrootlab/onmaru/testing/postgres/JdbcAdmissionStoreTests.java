package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.operations.admission.AdmissionDecision;
import com.yrootlab.onmaru.operations.admission.AdmissionPolicy;
import com.yrootlab.onmaru.operations.admission.AdmissionRejectionReason;
import com.yrootlab.onmaru.operations.admission.AdmissionRequest;
import com.yrootlab.onmaru.operations.admission.AdmissionService;
import com.yrootlab.onmaru.operations.admission.AdmissionSubject;
import com.yrootlab.onmaru.operations.admission.OperationBudget;
import com.yrootlab.onmaru.operations.admission.SubjectType;
import com.yrootlab.onmaru.persistence.operations.admission.JdbcAdmissionStore;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcAdmissionStoreTests {

    private static final int POSTGRES_PORT = 5432;
    private static final String DATABASE = "onmaru_test";
    private static final String USERNAME = "onmaru_test";
    private static final String PASSWORD = "onmaru_test";
    private static final GenericContainer<?> postgres = new GenericContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5-alpine"))
            .withExposedPorts(POSTGRES_PORT)
            .withEnv("POSTGRES_DB", DATABASE)
            .withEnv("POSTGRES_USER", USERNAME)
            .withEnv("POSTGRES_PASSWORD", PASSWORD)
            .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2));

    private DataSource dataSource;
    private AdmissionPolicy policy;
    private AdmissionRequest request;

    @BeforeAll
    static void startPostgres() {
        postgres.start();
    }

    @AfterAll
    static void stopPostgres() {
        postgres.stop();
    }

    @BeforeEach
    void resetDatabase() throws Exception {
        try (var connection = DriverManager.getConnection(jdbcUrl(), USERNAME, PASSWORD)) {
            PostgresTestDatabase.reset(connection);
        }
        Flyway.configure()
                .dataSource(jdbcUrl(), USERNAME, PASSWORD)
                .locations("classpath:db/migration/baseline")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load()
                .migrate();
        dataSource = new DriverManagerDataSource(jdbcUrl(), USERNAME, PASSWORD);
        policy = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 5, Duration.ofDays(1))
        ));
        request = new AdmissionRequest(
                "journey.ai",
                new AdmissionSubject(SubjectType.MEMBER, "member-1")
        );
    }

    @Test
    void orphanCompensationIsRetriedOnceAndPreventsLateRunCreation() throws Exception {
        var store = new JdbcAdmissionStore(dataSource);
        var scope = new com.yrootlab.onmaru.operations.admission.AdmissionScope("journey.ai", SubjectType.MEMBER, "orphan");
        var id = java.util.UUID.randomUUID();
        var day = Instant.parse("2026-11-30T00:00:00Z");
        assertThat(store.reserve(scope, day, 1, 1, Duration.ofDays(1), Duration.ofSeconds(30), id).allowed()).isTrue();
        assertThat(store.refundExpiredReservations()).isZero();
        try (var c = dataSource.getConnection(); var sql = c.createStatement()) {
            sql.execute("UPDATE onmaru.operations_admission_reservations SET expires_at = now() - interval '1 second'");
        }
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = pool.invokeAll(List.<java.util.concurrent.Callable<Integer>>of(store::refundExpiredReservations, store::refundExpiredReservations));
            assertThat(futures.get(0).get() + futures.get(1).get()).isEqualTo(1);
        }
        try (var c = dataSource.getConnection(); var sql = c.createStatement()) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> sql.execute("""
                    INSERT INTO onmaru.discovery_runs(id,exploration_id,actor_key,base_version,status,created_at,deadline_at,generation,engine)
                    VALUES ('%s','%s','member:orphan',0,'QUEUED',now(),now()+interval '20 seconds',1,'LLM')
                    """.formatted(id, java.util.UUID.randomUUID())))
                    .isInstanceOf(SQLException.class).hasMessageContaining("reservation is no longer available");
        }
        assertThat(store.reserve(scope, day, 1, 1, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isTrue();
    }

    @Test
    void legacyReservationOnlyReturnsSlotAndCannotRefundUnknownOriginalWindow() throws Exception {
        var store = new JdbcAdmissionStore(dataSource);
        var scope = new com.yrootlab.onmaru.operations.admission.AdmissionScope("journey.ai", SubjectType.MEMBER, "legacy");
        var id = java.util.UUID.randomUUID();
        var day = Instant.parse("2026-11-30T00:00:00Z");
        assertThat(store.reserve(scope, day, 2, 1, Duration.ofDays(1), Duration.ofSeconds(30), id).allowed()).isTrue();
        try (var c = dataSource.getConnection(); var sql = c.createStatement()) {
            sql.execute("UPDATE onmaru.operations_admission_reservations SET refund_eligible = false");
        }
        assertThat(store.settleRun(id, true)).isTrue();
        assertThat(store.settleRun(id, true)).isFalse();
        assertThat(store.reserve(scope, day, 2, 1, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isTrue();
        assertThat(store.reserve(scope, day, 2, 1, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isFalse();
        assertThat(count("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE refunded = false")).isEqualTo(1);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "COMPLETED, INITIAL_BOARD, false", "COMPLETED, CLARIFICATION_REQUIRED, false",
        "COMPLETED, NO_RESULTS, false", "FAILED, , true", "CANCELLED, , true"})
    void replaysMissedTerminalNotificationAndKeepsSettlementDiagnostic(String status, String outcome, boolean refund) throws Exception {
        var run = java.util.UUID.randomUUID();
        var member = java.util.UUID.randomUUID();
        var exploration = java.util.UUID.randomUUID();
        var store = new JdbcAdmissionStore(dataSource);
        var scope = new com.yrootlab.onmaru.operations.admission.AdmissionScope("journey.ai", SubjectType.MEMBER, member.toString());
        var now = Instant.parse("2026-11-30T00:00:00Z");
        assertThat(store.reserve(scope, now, 1, 1, Duration.ofDays(1), Duration.ofSeconds(30), run).allowed()).isTrue();
        try (var c = dataSource.getConnection(); var sql = c.createStatement()) {
            sql.execute("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES ('%s','ACTIVE',now())".formatted(member));
            sql.execute("""
                    INSERT INTO onmaru.discovery_explorations(id,owner_member_id,state_version,pinned_refs,excluded_refs,created_at,updated_at)
                    VALUES ('%s','%s',0,'[]','[]',now(),now())
                    """.formatted(exploration, member));
            try (var statement = c.prepareStatement("""
                    INSERT INTO onmaru.discovery_runs(id,exploration_id,actor_key,base_version,status,outcome,created_at,deadline_at,generation,engine)
                    VALUES (?, ?, ?, 0, ?::onmaru.discovery_run_status, ?, now(), now()+interval '20 seconds', 1, 'LLM')
                    """)) {
                statement.setObject(1, run); statement.setObject(2, exploration);
                statement.setString(3, "member:" + member); statement.setString(4, status); statement.setString(5, outcome);
                statement.executeUpdate();
            }
        }
        var replay = new com.yrootlab.onmaru.worker.journey.JourneyAdmissionSettlement(dataSource,
                new AdmissionService(store, Clock.fixed(now, ZoneOffset.UTC)));
        replay.reconcile();
        replay.reconcile();
        assertThat(store.settleRun(run, !refund)).isFalse();
        assertThat(store.reserve(scope, now, 1, 1, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isEqualTo(refund);
        assertThat(count("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE settled_at IS NOT NULL AND refunded = " + refund)).isEqualTo(1);
    }

    @Test
    void reservationRefundIsAtomicAndDoesNotTouchNewWindow() throws Exception {
        var store = new JdbcAdmissionStore(dataSource);
        var day = Instant.parse("2026-11-29T00:00:00Z");
        var scope = new com.yrootlab.onmaru.operations.admission.AdmissionScope("journey.ai", SubjectType.MEMBER, "member-1");
        var id = java.util.UUID.randomUUID();
        assertThat(store.reserve(scope, day, 1, 2, Duration.ofDays(1), Duration.ofSeconds(30), id).allowed()).isTrue();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = new ArrayList<java.util.concurrent.Callable<Boolean>>();
            for (int i = 0; i < 20; i++) tasks.add(() -> store.settleRun(id, true));
            int settled = 0;
            for (var result : pool.invokeAll(tasks)) if (result.get()) settled++;
            assertThat(settled).isEqualTo(1);
        }
        var old = java.util.UUID.randomUUID();
        assertThat(store.reserve(scope, day, 1, 2, Duration.ofDays(1), Duration.ofSeconds(30), old).allowed()).isTrue();
        var next = day.plus(Duration.ofDays(1));
        assertThat(store.reserve(scope, next, 1, 2, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isTrue();
        assertThat(store.settleRun(old, true)).isTrue();
        assertThat(store.reserve(scope, next, 1, 2, Duration.ofDays(1), Duration.ofSeconds(30), java.util.UUID.randomUUID()).allowed()).isFalse();
        assertThat(count("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE refunded = true")).isEqualTo(2);
    }

    @Test
    void anchoredRolloverPreservesPersistentActiveSlotsThroughStartAndConsumePaths() {
        var anchor = Instant.parse("2026-09-30T15:00:00Z");
        var anchoredPolicy = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 2, Duration.ofDays(31), 1, anchor)));
        var beforeEnd = new AdmissionService(new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-10-31T14:59:59Z"), ZoneOffset.UTC));
        var atEnd = new AdmissionService(new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-10-31T15:00:00Z"), ZoneOffset.UTC));
        var consumeRequest = new AdmissionRequest("journey.ai", new AdmissionSubject(SubjectType.MEMBER, "member-2"));
        assertThat(beforeEnd.admitActive(request, anchoredPolicy).allowed()).isTrue();
        assertThat(beforeEnd.admitActive(consumeRequest, anchoredPolicy).allowed()).isTrue();

        assertThat(atEnd.admit(consumeRequest, anchoredPolicy).allowed()).isTrue();
        for (var subject : List.of(request, consumeRequest)) {
            var blocked = atEnd.admitActive(subject, anchoredPolicy);
            assertThat(blocked.allowed()).isFalse();
            assertThat(blocked.reason()).isEqualTo(AdmissionRejectionReason.ACTIVE_LIMIT);
        }
        assertThat(count("""
                SELECT COUNT(*) FROM onmaru.operations_admission
                WHERE window_start = TIMESTAMPTZ '2026-10-31T15:00:00Z' AND active_count = 1
                """)).isEqualTo(2);
        assertThat(count("SELECT consumed FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isZero();
        for (var subject : List.of(request, consumeRequest)) {
            atEnd.releaseActive(subject, anchoredPolicy);
            assertThat(atEnd.admitActive(subject, anchoredPolicy).allowed()).isTrue();
        }
    }

    @Test
    void anchoredMonthPersistsExactKstStartAndResetsAtTheExactEnd() {
        var anchor = Instant.parse("2026-09-30T15:00:00Z");
        var anchoredPolicy = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 2, Duration.ofDays(31), 0, anchor)));
        var atStart = new AdmissionService(new JdbcAdmissionStore(dataSource), Clock.fixed(anchor, ZoneOffset.UTC));

        assertThat(atStart.admit(request, anchoredPolicy).allowed()).isTrue();
        assertThat(atStart.admit(request, anchoredPolicy).allowed()).isTrue();
        assertThat(atStart.admit(request, anchoredPolicy).allowed()).isFalse();
        assertThat(count("""
                SELECT COUNT(*) FROM onmaru.operations_admission
                WHERE scope_key = 'journey.ai:MEMBER:member-1'
                  AND window_start = TIMESTAMPTZ '2026-09-30T15:00:00Z' AND consumed = 2
                """)).isEqualTo(1);
        var beforeEnd = new AdmissionService(new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-10-31T14:59:59Z"), ZoneOffset.UTC));
        var rejected = beforeEnd.admit(request, anchoredPolicy);
        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfter()).isEqualTo(Duration.ofSeconds(1));
        var atEnd = new AdmissionService(new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-10-31T15:00:00Z"), ZoneOffset.UTC));
        assertThat(atEnd.admit(request, anchoredPolicy).allowed()).isTrue();
        assertThat(count("""
                SELECT COUNT(*) FROM onmaru.operations_admission
                WHERE scope_key = 'journey.ai:MEMBER:member-1'
                  AND window_start = TIMESTAMPTZ '2026-10-31T15:00:00Z' AND consumed = 1
                """)).isEqualTo(1);
    }

    @Test
    void concurrentAnchoredActiveAdmissionAllowsOneSlotAndNoMoreThanTwoStarts() throws Exception {
        var anchor = Instant.parse("2026-09-30T15:00:00Z");
        var anchoredPolicy = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 2, Duration.ofDays(31), 1, anchor)));
        var service = new AdmissionService(new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-10-31T14:59:59Z"), ZoneOffset.UTC));
        var results = Collections.synchronizedList(new ArrayList<AdmissionDecision>());
        var ready = new CountDownLatch(10);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(10)) {
            for (int index = 0; index < 10; index++) {
                executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    results.add(service.admitActive(request, anchoredPolicy));
                    return null;
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(results).hasSize(10);
        assertThat(results.stream().filter(AdmissionDecision::allowed)).hasSize(1);
        assertThat(results.stream().filter(decision -> !decision.allowed()).map(AdmissionDecision::reason))
                .containsOnly(AdmissionRejectionReason.ACTIVE_LIMIT);
        assertThat(count("""
                SELECT COUNT(*) FROM onmaru.operations_admission
                WHERE scope_key = 'journey.ai:MEMBER:member-1'
                  AND window_start = TIMESTAMPTZ '2026-09-30T15:00:00Z'
                  AND consumed = 1 AND active_count = 1
                """)).isEqualTo(1);
        service.releaseActive(request, anchoredPolicy);
        assertThat(service.admitActive(request, anchoredPolicy).allowed()).isTrue();
        service.releaseActive(request, anchoredPolicy);
        var third = service.admitActive(request, anchoredPolicy);
        assertThat(third.allowed()).isFalse();
        assertThat(third.reason()).isEqualTo(AdmissionRejectionReason.QUOTA_EXCEEDED);
        assertThat(third.retryAfter()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void concurrentDailyAdmissionApprovesNoMoreThanLimitAndAuditsEveryAttempt() throws Exception {
        var service = new AdmissionService(
                new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-09-15T14:59:59Z"), ZoneOffset.UTC)
        );
        var results = Collections.synchronizedList(new ArrayList<AdmissionDecision>());
        var ready = new CountDownLatch(20);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(20)) {
            for (int index = 0; index < 20; index++) {
                executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    results.add(service.admit(request, policy));
                    return null;
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(results).hasSize(20);
        assertThat(results.stream().filter(AdmissionDecision::allowed)).hasSize(5);
        assertThat(results.stream().filter(decision -> !decision.allowed())).hasSize(15);
        assertThat(results.stream()
                .filter(decision -> !decision.allowed())
                .map(AdmissionDecision::retryAfter)
                .distinct()).containsExactly(Duration.ofSeconds(1));
        assertThat(count("SELECT consumed FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM onmaru.operations_admission_audit")).isEqualTo(20);
        assertThat(count("""
                SELECT COUNT(*)
                FROM onmaru.operations_admission_audit
                WHERE operation = 'journey.ai' AND subject_type = 'MEMBER' AND decision = 'ALLOWED'
                """)).isEqualTo(5);
        assertThat(count("""
                SELECT COUNT(*)
                FROM onmaru.operations_admission_audit
                WHERE operation = 'journey.ai' AND subject_type = 'MEMBER' AND decision = 'REJECTED'
                """)).isEqualTo(15);
    }

    @Test
    void kstMidnightStartsNewPersistentWindow() {
        var beforeKstMidnight = new AdmissionService(
                new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-09-15T14:59:59Z"), ZoneOffset.UTC)
        );
        var afterKstMidnight = new AdmissionService(
                new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-09-15T15:00:00Z"), ZoneOffset.UTC)
        );
        var onePerDay = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 1, Duration.ofDays(1))
        ));

        assertThat(beforeKstMidnight.admit(request, onePerDay).allowed()).isTrue();
        assertThat(beforeKstMidnight.admit(request, onePerDay).retryAfter()).isEqualTo(Duration.ofSeconds(1));
        assertThat(afterKstMidnight.admit(request, onePerDay).allowed()).isTrue();
        assertThat(count("SELECT consumed FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM onmaru.operations_admission_audit")).isEqualTo(3);
    }

    @Test
    void concurrentActiveAdmissionApprovesOneSlotAndReleaseReturnsCapacityWithoutBurningRejectedQuota()
            throws Exception {
        var service = new AdmissionService(
                new JdbcAdmissionStore(dataSource),
                Clock.fixed(Instant.parse("2026-09-15T03:00:05Z"), ZoneOffset.UTC)
        );
        var activePolicy = new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 2, Duration.ofDays(1), 1)
        ));
        var results = Collections.synchronizedList(new ArrayList<AdmissionDecision>());
        var ready = new CountDownLatch(10);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(10)) {
            for (int index = 0; index < 10; index++) {
                executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    results.add(service.admitActive(request, activePolicy));
                    return null;
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            executor.shutdown();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(results).hasSize(10);
        assertThat(results.stream().filter(AdmissionDecision::allowed)).hasSize(1);
        assertThat(results.stream()
                .filter(decision -> !decision.allowed())
                .map(AdmissionDecision::reason)
                .distinct()).containsExactly(AdmissionRejectionReason.ACTIVE_LIMIT);
        assertThat(count("SELECT active_count FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isEqualTo(1);
        assertThat(count("SELECT consumed FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*)
                FROM onmaru.operations_admission_audit
                WHERE decision = 'REJECTED' AND reason = 'ACTIVE_LIMIT'
                """)).isEqualTo(9);

        service.releaseActive(request, activePolicy);
        assertThat(count("SELECT active_count FROM onmaru.operations_admission WHERE scope_key = 'journey.ai:MEMBER:member-1'"))
                .isZero();
        assertThat(service.admitActive(request, activePolicy).allowed()).isTrue();
        service.releaseActive(request, activePolicy);
        var quotaRejected = service.admitActive(request, activePolicy);
        assertThat(quotaRejected.allowed()).isFalse();
        assertThat(quotaRejected.reason()).isEqualTo(AdmissionRejectionReason.QUOTA_EXCEEDED);
    }

    private int count(String sql) {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String jdbcUrl() {
        return "jdbc:postgresql://%s:%d/%s".formatted(
                postgres.getHost(), postgres.getMappedPort(POSTGRES_PORT), DATABASE);
    }

    private record DriverManagerDataSource(String url, String username, String password) implements DataSource {
        @Override
        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection(url, username, password);
        }

        @Override
        public Connection getConnection(String suppliedUsername, String suppliedPassword) throws SQLException {
            return DriverManager.getConnection(url, suppliedUsername, suppliedPassword);
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            throw new SQLException("not a wrapper");
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return false;
        }

        @Override
        public PrintWriter getLogWriter() throws SQLException {
            return DriverManager.getLogWriter();
        }

        @Override
        public void setLogWriter(PrintWriter out) throws SQLException {
            DriverManager.setLogWriter(out);
        }

        @Override
        public void setLoginTimeout(int seconds) throws SQLException {
            DriverManager.setLoginTimeout(seconds);
        }

        @Override
        public int getLoginTimeout() throws SQLException {
            return DriverManager.getLoginTimeout();
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }
    }
}
