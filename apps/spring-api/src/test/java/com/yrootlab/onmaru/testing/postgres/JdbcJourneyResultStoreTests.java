package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.journey.worker.JourneyResultEngine;
import com.yrootlab.onmaru.journey.worker.PersistJourneyResultCommand;
import com.yrootlab.onmaru.journey.worker.PersistJourneyResultResult;
import com.yrootlab.onmaru.journey.worker.WorkerDegradedReason;
import com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyResultStore;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcJourneyResultStoreTests {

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
    private JdbcJourneyResultStore store;
    private UUID memberId;
    private UUID explorationId;
    private UUID runId;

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
        store = new JdbcJourneyResultStore(dataSource);
        memberId = UUID.randomUUID();
        explorationId = UUID.randomUUID();
        runId = UUID.randomUUID();
        insertFixture("RUNNING", "30 seconds");
    }

    private com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding() {
        var source=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e1","place:001","src-1","rev-1",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A);
        var claim=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c1","FACT","위치 근거",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A,List.of(source));
        return new com.yrootlab.onmaru.journey.exploration.GroundingDetails(Map.of("place:001",new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(claim))),List.of(),null,null,List.of());
    }
    private PersistJourneyResultCommand groundedCommand() {return new PersistJourneyResultCommand(runId,explorationId,0,JourneyResultEngine.LLM,null,List.of("place:001"),"PROPOSAL",Map.of("place:001","기존 이유"),"보존할 요약",null,null,grounding(),Map.of("region",List.of("jeonju")));}
    @Test void groundingCommitsWithBoardAndTurnAndLegacyMalformedMetadataNeverBecomesCertified() throws Exception {
        insertTurnForRun();assertThat(store.persist(groundedCommand())).isEqualTo(PersistJourneyResultResult.PERSISTED);
        var dao=new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper());
        assertThat(dao.find(explorationId).orElseThrow().board().grounding()).isEqualTo(grounding());
        assertThat(queryString("SELECT shown_place_ids->>0 FROM onmaru.discovery_explorations WHERE id='"+explorationId+"'"))
                .isEqualTo("place:001");
        assertThat(queryString("SELECT need_state->>'region' FROM onmaru.discovery_explorations WHERE id='"+explorationId+"'"))
                .isEqualTo("[\"jeonju\"]");
        var response=dao.listTurns(explorationId,20,null).items().getFirst().response();
        assertThat(response.grounding()).isEqualTo(grounding());assertThat(response.summary()).isEqualTo("보존할 요약");
        assertThat(queryString("SELECT turn_response->'grounding'->>'unverifiedConditionsStatus' FROM onmaru.discovery_turns WHERE run_id='"+runId+"'")).isEqualTo("NOT_REPORTED");
        try(var c=dataSource.getConnection();var sql=c.createStatement()) {
            sql.execute("UPDATE onmaru.discovery_explorations SET board=board-'grounding'");
            sql.execute("UPDATE onmaru.discovery_turns SET turn_response=jsonb_set(turn_response,'{grounding}','{\"unverifiedConditionsStatus\":\"REPORTED\",\"unverifiedConditions\":[]}'::jsonb)");
        }
        assertThat(dao.find(explorationId).orElseThrow().board().grounding().places()).isEmpty();
        var legacy=dao.listTurns(explorationId,20,null).items().getFirst().response();
        assertThat(legacy.summary()).isEqualTo("보존할 요약");assertThat(legacy.grounding().unverifiedConditionsStatus().name()).isEqualTo("REPORTED");assertThat(legacy.grounding().unverifiedConditions()).isEmpty();
        var actor=com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(memberId);
        var service=new com.yrootlab.onmaru.journey.exploration.ExplorationService(dao,r->{},java.time.Clock.systemUTC());
        org.assertj.core.api.Assertions.assertThatThrownBy(()->service.listTurns(com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(UUID.randomUUID()),explorationId,20,null)).isInstanceOf(com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException.class);
        assertThat(service.delete(actor,explorationId)).isTrue();
        org.assertj.core.api.Assertions.assertThatThrownBy(()->service.listTurns(actor,explorationId,20,null)).isInstanceOf(com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException.class);
    }
    @Test void failedTurnMetadataWriteRollsBackTheAuthoritativeBoard() throws Exception {
        insertTurnForRun();
        try(var c=dataSource.getConnection();var sql=c.createStatement()) {
            sql.execute("CREATE FUNCTION onmaru.reject_grounding_test() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test storage failure'; END $$");
            sql.execute("CREATE TRIGGER reject_grounding_test BEFORE UPDATE ON onmaru.discovery_turns FOR EACH ROW EXECUTE FUNCTION onmaru.reject_grounding_test()");
        }
        org.assertj.core.api.Assertions.assertThatThrownBy(()->store.persist(groundedCommand())).isInstanceOf(IllegalStateException.class);
        assertThat(queryInt("SELECT state_version FROM onmaru.discovery_explorations WHERE id='"+explorationId+"'")).isZero();
        assertThat(queryString("SELECT board::text FROM onmaru.discovery_explorations WHERE id='"+explorationId+"'")).isNull();
    }

    @Test
    void persistsBaselineBoardOnlyForActiveRunningRunAndMatchingBaseVersion() {
        var result = store.persist(new PersistJourneyResultCommand(
                runId,
                explorationId,
                0,
                JourneyResultEngine.BASELINE,
                WorkerDegradedReason.AI_TIMEOUT,
                List.of("place:001", "place:002"),
                "INITIAL_BOARD"));

        assertThat(result).isEqualTo(PersistJourneyResultResult.PERSISTED);
        assertThat(queryString("""
                SELECT board->>'engine'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("BASELINE");
        assertThat(queryString("""
                SELECT board->>'degradedReason'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("AI_TIMEOUT");
        assertThat(queryInt("""
                SELECT state_version
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo(1);
        assertThat(queryString("SELECT shown_place_ids::text FROM onmaru.discovery_explorations WHERE id='"+explorationId+"'"))
                .isEqualTo("[]");
    }

    @Test
    void discardsTerminalRunWithoutWritingBoard() throws Exception {
        updateRunStatus("CANCELLED");

        var result = store.persist(command());

        assertThat(result).isEqualTo(PersistJourneyResultResult.DISCARDED_TERMINAL);
        assertThat(queryString("""
                SELECT board::text
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isNull();
    }

    @Test
    void discardsExpiredRunWithoutWritingBoard() throws Exception {
        expireRun();

        var result = store.persist(command());

        assertThat(result).isEqualTo(PersistJourneyResultResult.DISCARDED_EXPIRED);
        assertThat(queryString("""
                SELECT board::text
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isNull();
    }

    /**
     * Regression: the deadline used to be judged by the database clock while the worker used the app clock, so a
     * result finished before the deadline on the app clock was discarded. The injected clock now decides.
     */
    @Test
    void judgesDeadlineWithInjectedClockNotDatabaseClock() throws Exception {
        setRunDeadlineOffset("-500 milliseconds");
        var appClockBehindDatabase = new JdbcJourneyResultStore(dataSource,
                java.time.Clock.fixed(java.time.Instant.now().minus(java.time.Duration.ofHours(1)),
                        java.time.ZoneOffset.UTC));

        var result = appClockBehindDatabase.persist(command());

        assertThat(result).isEqualTo(PersistJourneyResultResult.PERSISTED);
    }

    @Test
    void persistsLlmProposalWithPlaceReasonsAndSummaryText() {
        var reasons = new java.util.LinkedHashMap<String, String>();
        reasons.put("p-jeonju-1", "전주 한옥의 \"고요한\"\n골목길 산책 코스");
        reasons.put("p-jeonju-2", "조선 태조 어진을 모신 공간");
        insertTurnForRun();

        var result = store.persist(new PersistJourneyResultCommand(
                runId,
                explorationId,
                0,
                JourneyResultEngine.LLM,
                null,
                List.of("p-jeonju-1", "p-jeonju-2"),
                "PROPOSAL",
                reasons,
                "전주 한옥과 역사를 함께 둘러보는 하루 코스"));

        assertThat(result).isEqualTo(PersistJourneyResultResult.PERSISTED);
        assertThat(queryString("""
                SELECT board->>'engine'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("LLM");
        assertThat(queryString("""
                SELECT board->>'outcome'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("PROPOSAL");
        assertThat(queryString("""
                SELECT board->'placeReasons'->>'p-jeonju-1'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("전주 한옥의 \"고요한\"\n골목길 산책 코스");
        assertThat(queryString("""
                SELECT board->>'summaryText'
                FROM onmaru.discovery_explorations
                WHERE id = '%s'
                """.formatted(explorationId))).isEqualTo("전주 한옥과 역사를 함께 둘러보는 하루 코스");
        assertThat(queryString("""
                SELECT turn_response->>'outcome'
                FROM onmaru.discovery_turns
                WHERE run_id = '%s'
                """.formatted(runId))).isEqualTo("PROPOSAL");
        assertThat(queryString("""
                SELECT turn_response->>'summary'
                FROM onmaru.discovery_turns
                WHERE run_id = '%s'
                """.formatted(runId))).isEqualTo("전주 한옥과 역사를 함께 둘러보는 하루 코스");
        assertThat(queryString("""
                SELECT ordered_refs->>1
                FROM onmaru.discovery_turns
                WHERE run_id = '%s'
                """.formatted(runId))).isEqualTo("p-jeonju-2");
        assertThat(queryString("""
                SELECT place_reasons->>'p-jeonju-1'
                FROM onmaru.discovery_turns
                WHERE run_id = '%s'
                """.formatted(runId))).isEqualTo("전주 한옥의 \"고요한\"\n골목길 산책 코스");
    }

    @Test
    void storesEmptyResultReasonOnTurnWithoutCreatingBoardCards() {
        insertTurnForRun();
        var result = store.persist(new PersistJourneyResultCommand(
                runId, explorationId, 0, JourneyResultEngine.LLM, null, List.of(), "NO_RESULTS",
                Map.of(), null, "NO_RELEVANT_CANDIDATES"));
        assertThat(result).isEqualTo(PersistJourneyResultResult.PERSISTED);
        assertThat(queryString("""
                SELECT result_reason
                FROM onmaru.discovery_turns
                WHERE run_id = '%s'
                """.formatted(runId))).isEqualTo("NO_RELEVANT_CANDIDATES");
    }

    private void insertTurnForRun() {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO onmaru.discovery_turns (
                        id, exploration_id, client_turn_id, query, base_version, region_code,
                        clarification_id, run_id, created_at
                    ) VALUES (gen_random_uuid(), '%s', gen_random_uuid(), '전주 한옥 코스', 0, 'kr-45-jeonju',
                        NULL, '%s', CURRENT_TIMESTAMP)
                    """.formatted(explorationId, runId));
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private PersistJourneyResultCommand command() {
        return new PersistJourneyResultCommand(
                runId,
                explorationId,
                0,
                JourneyResultEngine.BASELINE,
                WorkerDegradedReason.AI_TIMEOUT,
                List.of("place:001"),
                "INITIAL_BOARD");
    }

    /** Moves the existing run's deadline; the run is created with the default 30-second deadline. */
    private void setRunDeadlineOffset(String offset) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE onmaru.discovery_runs
                    SET deadline_at = CURRENT_TIMESTAMP + INTERVAL '%s'
                    WHERE id = '%s'
                    """.formatted(offset, runId));
        }
    }

    private void insertFixture(String status, String deadlineOffset) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO onmaru.identity_members (id, status, created_at)
                    VALUES ('%s', 'ACTIVE', CURRENT_TIMESTAMP)
                    """.formatted(memberId));
            statement.execute("""
                    INSERT INTO onmaru.discovery_explorations (
                        id, owner_member_id, state_version, pinned_refs, excluded_refs, created_at, updated_at
                    ) VALUES ('%s', '%s', 0, '[]'::jsonb, '[]'::jsonb, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """.formatted(explorationId, memberId));
            statement.execute("""
                    INSERT INTO onmaru.discovery_runs (
                        id, exploration_id, actor_key, base_version, status, stage, outcome,
                        created_at, deadline_at, started_at, generation, error_code, engine
                    ) VALUES (
                        '%s', '%s', 'actor:member:%s', 0, '%s', 'PERSISTING', NULL,
                        CURRENT_TIMESTAMP - INTERVAL '1 second',
                        CURRENT_TIMESTAMP + INTERVAL '%s',
                        CURRENT_TIMESTAMP, 4, NULL, 'LLM'
                    )
                    """.formatted(runId, explorationId, memberId, status, deadlineOffset));
        }
    }

    private void updateRunStatus(String status) throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE onmaru.discovery_runs
                    SET status = '%s', stage = NULL
                    WHERE id = '%s'
                    """.formatted(status, runId));
        }
    }

    private void expireRun() throws SQLException {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE onmaru.discovery_runs
                    SET deadline_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
                    WHERE id = '%s'
                    """.formatted(runId));
        }
    }

    private String queryString(String sql) {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getString(1);
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private int queryInt(String sql) {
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

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            throw new SQLFeatureNotSupportedException();
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return false;
        }
    }
}
