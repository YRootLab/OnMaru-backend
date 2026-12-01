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

class JdbcJourneyDiagnosticStoreTests {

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


    private java.util.UUID member=java.util.UUID.randomUUID();
    private java.util.UUID exploration=java.util.UUID.randomUUID();
    private java.util.UUID run=java.util.UUID.randomUUID();
    private java.util.UUID turn=java.util.UUID.randomUUID();
    private void seed() throws Exception {
        member=java.util.UUID.randomUUID(); exploration=java.util.UUID.randomUUID();run=java.util.UUID.randomUUID();turn=java.util.UUID.randomUUID();
        try(var c=dataSource.getConnection();var s=c.createStatement()) {
            s.execute("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES ('%s','ACTIVE',now())".formatted(member));
        }
        var store=new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper());
        var now=Instant.now();
        var r=new com.yrootlab.onmaru.journey.exploration.ExplorationRun(run,
                com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus.QUEUED,"LLM",null,null,null,now,null,now.plusSeconds(20));
        store.create(new com.yrootlab.onmaru.journey.exploration.ExplorationState(exploration,
                com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),0,"jeonju",r,now),turn,
                "raw-private-user@example.com",now);
    }
    private void sql(String text) throws Exception {try(var c=dataSource.getConnection();var s=c.createStatement()){s.execute(text);}}
    private String text(String sql) throws Exception {try(var c=dataSource.getConnection();var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getString(1);}}

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"COMPLETED, CLARIFICATION_REQUIRED", "COMPLETED, INITIAL_BOARD", "COMPLETED, NO_RESULTS", "FAILED,", "CANCELLED,"})
    void terminalPathsCreateOneDiagnosticWithoutRawInput(String status,String outcome) throws Exception {
        seed();
        assertThat(text("SELECT masked_query FROM onmaru.journey_turn_diagnostics")).isNull();
        var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        d.safeQuery(run,"[REDACTED] 여행",java.util.Map.of("corpusRevision","rev-1"));
        d.summary(run,new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(java.util.Map.of("llmUsed",true,"latenciesMs",java.util.Map.of("total",10.5)),null,java.util.Map.of()));
        sql("UPDATE onmaru.discovery_runs SET status='%s',outcome=%s,error_code=%s WHERE id='%s'".formatted(status,
                outcome==null?"NULL":"'"+outcome+"'",status.equals("FAILED")?"'AI_TIMEOUT'":"NULL",run));
        sql("UPDATE onmaru.discovery_runs SET status='%s' WHERE id='%s'".formatted(status,run));
        assertThat(count("SELECT count(*) FROM onmaru.journey_turn_diagnostics WHERE finalized_at IS NOT NULL")).isEqualTo(1);
        assertThat(text("SELECT row_to_json(d)::text FROM onmaru.journey_turn_diagnostics d")).doesNotContain("raw-private",member.toString()).contains("REDACTED","latencies");
        assertThat(text("SELECT member_id_hash FROM onmaru.journey_turn_diagnostics")).matches("[a-f0-9]{64}");
        assertThat(text("SELECT status FROM onmaru.journey_turn_diagnostics")).isEqualTo(status);
        if(status.equals("FAILED")) assertThat(text("SELECT failure_code FROM onmaru.journey_turn_diagnostics")).isEqualTo("AI_TIMEOUT");
        assertThat(d.findByRunId(run)).singleElement().satisfies(row -> {
            assertThat(row.status()).isEqualTo(status); assertThat(row.stepSummary()).containsKey("latenciesMs");
        });
        assertThat(d.observeTerminal()).containsEntry(status,1);
        assertThat(d.observeTerminal()).isEmpty();
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"safe_query, INITIAL_BOARD, false","plan_summary, INITIAL_BOARD, false","result_summary, INITIAL_BOARD, false","result_summary, NO_RESULTS, false"})
    void diagnosticFailurePreservesResultTerminalStateAndUsageRefund(String stage,String outcome,boolean refund) throws Exception {
        seed();sql("UPDATE onmaru.discovery_runs SET status='RUNNING' WHERE id='"+run+"'");
        sql("CREATE FUNCTION onmaru.fail_diagnostic() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'diagnostic failure'; END $$");
        sql("CREATE TRIGGER test_fail_diagnostic BEFORE UPDATE ON onmaru.journey_turn_diagnostics FOR EACH ROW EXECUTE FUNCTION onmaru.fail_diagnostic()");
        var data=new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(java.util.Map.of("generated",true),null,java.util.Map.of());
        var command=new com.yrootlab.onmaru.journey.worker.PersistJourneyResultCommand(run,exploration,0,
                com.yrootlab.onmaru.journey.worker.JourneyResultEngine.LLM,null,List.of(),outcome,java.util.Map.of(),null,null,data);
        var result=new com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyResultStore(dataSource);
        var admission=new JdbcAdmissionStore(dataSource);
        // Use the production service's fixed daily boundary, not an arbitrary nanosecond JDBC window.
        var now=Instant.parse("2026-11-30T12:00:00Z");
        var admissionService=new AdmissionService(admission,Clock.fixed(now,ZoneOffset.UTC));
        var dailyPolicy=new AdmissionPolicy(Duration.ofMinutes(1),List.of(new OperationBudget("journey.ai",SubjectType.MEMBER,1,Duration.ofDays(1),1)));
        var dailyRequest=new AdmissionRequest("journey.ai",new AdmissionSubject(SubjectType.MEMBER,member.toString()));
        assertThat(admissionService.reserve(dailyRequest,dailyPolicy,run).allowed()).isTrue();
        // KST midnight is represented by this exact UTC instant, reused by the same fixed service.
        assertThat(count("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE window_start='2026-11-29T15:00:00Z'")).isEqualTo(1);
        var diagnostics=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        if(stage.equals("safe_query")) com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.bestEffort(stage,()->diagnostics.safeQuery(run,"안전한 여행",java.util.Map.of()));
        if(stage.equals("plan_summary")) com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.bestEffort(stage,()->diagnostics.summary(run,data));
        assertThat(result.persist(command)).isEqualTo(com.yrootlab.onmaru.journey.worker.PersistJourneyResultResult.PERSISTED);
        assertThat(count("SELECT state_version FROM onmaru.discovery_explorations")).isEqualTo(1);
        assertThat(text("SELECT board::text FROM onmaru.discovery_explorations")).isNotNull();
        assertThat(text("SELECT step_summary::text FROM onmaru.journey_turn_diagnostics")).doesNotContain("generated");
        sql("UPDATE onmaru.discovery_runs SET status='COMPLETED',outcome='"+outcome+"' WHERE id='"+run+"'");
        assertThat(text("SELECT status FROM onmaru.discovery_runs")).isEqualTo("COMPLETED");
        var replay=new com.yrootlab.onmaru.worker.journey.JourneyAdmissionSettlement(dataSource,admissionService);
        replay.reconcile();replay.reconcile();
        assertThat(count("SELECT count(*) FROM onmaru.operations_admission_reservations WHERE refunded="+refund+" AND settled_at IS NOT NULL")).isEqualTo(1);
        assertThat(admissionService.reserve(dailyRequest,dailyPolicy,java.util.UUID.randomUUID()).allowed()).isEqualTo(refund);
        sql("DROP TRIGGER test_fail_diagnostic ON onmaru.journey_turn_diagnostics");
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"08006","40001"})
    void unrecoverableDiagnosticSqlStatesDoNotPretendResultSuccess(String state) throws Exception {
        seed();sql("UPDATE onmaru.discovery_runs SET status='RUNNING' WHERE id='"+run+"'");
        sql("CREATE FUNCTION onmaru.fail_diagnostic() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE SQLSTATE '"+state+"' USING MESSAGE='private failure'; END $$");
        sql("CREATE TRIGGER test_fail_diagnostic BEFORE UPDATE ON onmaru.journey_turn_diagnostics FOR EACH ROW EXECUTE FUNCTION onmaru.fail_diagnostic()");
        var data=new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(java.util.Map.of("generated",true),null,java.util.Map.of());
        var command=new com.yrootlab.onmaru.journey.worker.PersistJourneyResultCommand(run,exploration,0,
                com.yrootlab.onmaru.journey.worker.JourneyResultEngine.LLM,null,List.of(),"NO_RESULTS",java.util.Map.of(),null,null,data);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->new com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyResultStore(dataSource).persist(command)).isInstanceOf(IllegalStateException.class);
        assertThat(count("SELECT state_version FROM onmaru.discovery_explorations")).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(()->sql("UPDATE onmaru.discovery_runs SET status='COMPLETED',outcome='NO_RESULTS' WHERE id='"+run+"'")).isInstanceOf(SQLException.class);
        assertThat(text("SELECT status FROM onmaru.discovery_runs")).isEqualTo("RUNNING");
    }
    @Test void reactionOwnershipAndEventIdentityAreEnforced() throws Exception {
        seed();var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        var owner=com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member);var event=java.util.UUID.randomUUID();
        var type=com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.CARD_CLICK;
        org.assertj.core.api.Assertions.assertThatThrownBy(()->d.react(exploration,turn,
                com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(java.util.UUID.randomUUID()),event,type,Instant.now()))
                .isInstanceOf(com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException.class);
        d.react(exploration,turn,owner,event,type,Instant.now());d.react(exploration,turn,owner,event,type,Instant.now());
        assertThat(count("SELECT count(*) FROM onmaru.journey_turn_reactions")).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->d.react(exploration,turn,owner,event,
                com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.LIKE,Instant.now()))
                .isInstanceOf(com.yrootlab.onmaru.journey.exploration.ExplorationInputInvalidException.class);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={true,false})
    void withdrawalOrConversationDeletionErasesBothTablesAndPreventsResurrection(boolean withdrawal) throws Exception {
        seed();var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        d.react(exploration,turn,com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),java.util.UUID.randomUUID(),
                com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.DISLIKE,Instant.now());
        if(withdrawal) sql("UPDATE onmaru.identity_members SET status='DELETING' WHERE id='"+member+"'");
        else assertThat(new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper())
                .delete(com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),exploration,Instant.now())).isTrue();
        sql("UPDATE onmaru.discovery_runs SET status='FAILED',outcome=NULL,error_code='AI_TIMEOUT' WHERE id='"+run+"'");
        d.safeQuery(run,"safe",java.util.Map.of());
        assertThat(count("SELECT count(*) FROM onmaru.journey_turn_diagnostics")).isZero();
        assertThat(count("SELECT count(*) FROM onmaru.journey_turn_reactions")).isZero();
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={true,false})
    void concurrentTerminalAndReactionCannotResurrectErasedDiagnostics(boolean withdrawal) throws Exception {
        for(int i=0;i<3;i++) {
            seed();var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
            var ready=new java.util.concurrent.CountDownLatch(1);
            try(var pool=Executors.newFixedThreadPool(3)) {
                var erase=pool.submit(()-> {ready.await();
                    if(withdrawal) sql("UPDATE onmaru.identity_members SET status='DELETING' WHERE id='"+member+"'");
                    else new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper())
                            .delete(com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),exploration,Instant.now());return null;});
                var finish=pool.submit(()-> {ready.await();sql("UPDATE onmaru.discovery_runs SET status='FAILED',outcome=NULL,error_code='AI_TIMEOUT' WHERE id='"+run+"' AND status IN ('QUEUED','RUNNING')");return null;});
                var react=pool.submit(()-> {ready.await();try {d.react(exploration,turn,
                        com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),java.util.UUID.randomUUID(),
                        com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.LIKE,Instant.now());}
                    catch(com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException expected){} return null;});
                ready.countDown();erase.get(10,TimeUnit.SECONDS);finish.get(10,TimeUnit.SECONDS);react.get(10,TimeUnit.SECONDS);
            }
            assertThat(count("SELECT count(*) FROM onmaru.journey_turn_diagnostics")).isZero();
            assertThat(count("SELECT count(*) FROM onmaru.journey_turn_reactions")).isZero();
        }
    }

    @Test void technicalRunDeletionKeepsDiagnosticButConversationErasureStillPurgesIt() throws Exception {
        seed();
        sql("UPDATE onmaru.discovery_runs SET status='COMPLETED',outcome='NO_RESULTS' WHERE id='"+run+"'");
        sql("DELETE FROM onmaru.discovery_runs WHERE id='"+run+"'");
        var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        assertThat(d.findByRunId(run)).hasSize(1);
        assertThat(count("SELECT count(*) FROM onmaru.discovery_turns WHERE run_id IS NULL")).isEqualTo(1);
        assertThat(new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper())
                .delete(com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),exploration,Instant.now())).isTrue();
        assertThat(d.findByRunId(run)).isEmpty();
    }

    @Test void removesOnlyRecordsOlderThanNinetyDays() throws Exception {
        seed();var d=new com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore(dataSource);
        var owner=com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member);
        d.react(exploration,turn,owner,java.util.UUID.randomUUID(),com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.NO_RESPONSE_EXIT,Instant.now().minus(Duration.ofDays(91)));
        d.react(exploration,turn,owner,java.util.UUID.randomUUID(),com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType.LIKE,Instant.now());
        sql("UPDATE onmaru.journey_turn_diagnostics SET created_at=now()-interval '91 days'");
        assertThat(d.cleanup(Instant.now())).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM onmaru.journey_turn_reactions")).isEqualTo(1);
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
