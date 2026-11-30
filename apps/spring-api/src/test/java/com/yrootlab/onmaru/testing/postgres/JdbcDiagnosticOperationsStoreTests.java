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

class JdbcDiagnosticOperationsStoreTests {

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

    }


    private final Instant now=Instant.parse("2026-11-30T16:00:00Z");
    private final Instant start=Instant.parse("2026-11-29T15:00:00Z");
    private com.yrootlab.onmaru.persistence.operations.diagnostics.JdbcDiagnosticOperationsStore store(){return new com.yrootlab.onmaru.persistence.operations.diagnostics.JdbcDiagnosticOperationsStore(dataSource,Clock.fixed(now,ZoneOffset.UTC));}
    private record Seed(java.util.UUID turn,java.util.UUID run,java.util.UUID exploration,java.util.UUID member) { }
    private Seed seed(Instant at,String status,String outcome,boolean answer,String summary,Integer latency) throws Exception {
        var member=java.util.UUID.randomUUID();var e=java.util.UUID.randomUUID();var run=java.util.UUID.randomUUID();var turn=java.util.UUID.randomUUID();var actual=Instant.now();
        sql("INSERT INTO onmaru.identity_members(id,status,created_at) VALUES ('"+member+"','ACTIVE',now())");
        var dao=new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore(dataSource,new com.fasterxml.jackson.databind.ObjectMapper());
        var r=new com.yrootlab.onmaru.journey.exploration.ExplorationRun(run,com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus.QUEUED,"LLM",null,null,null,actual,null,actual.plusSeconds(20));
        dao.create(new com.yrootlab.onmaru.journey.exploration.ExplorationState(e,com.yrootlab.onmaru.journey.exploration.ExplorationActor.member(member),0,"jeonju",r,actual),turn,"raw-private-user@example.com",actual);
        try(var c=dataSource.getConnection();var s=c.prepareStatement("UPDATE onmaru.discovery_turns SET created_at=?,ordered_refs=?::jsonb WHERE client_turn_id=?")){s.setObject(1,at.atOffset(java.time.ZoneOffset.UTC));s.setString(2,answer?"[\"place-1\"]":"[]");s.setObject(3,turn);s.executeUpdate();}
        if(!status.equals("QUEUED")) sql("UPDATE onmaru.discovery_runs SET status='"+status+"',outcome="+(outcome==null?"NULL":"'"+outcome+"'")+" WHERE id='"+run+"'");
        var internal=java.util.UUID.fromString(text("SELECT id FROM onmaru.discovery_turns WHERE client_turn_id='"+turn+"'"));
        try(var c=dataSource.getConnection();var s=c.prepareStatement("UPDATE onmaru.journey_turn_diagnostics SET created_at=?,status=?,outcome=?,failure_code=?,masked_query=?,step_summary=?::jsonb,stage_latencies_ms=?::jsonb WHERE run_id=?")){
            s.setObject(1,at.atOffset(java.time.ZoneOffset.UTC));s.setString(2,status);s.setString(3,outcome);s.setString(4,status.equals("FAILED")?"PROVIDER_ERROR":outcome!=null&&outcome.equals("CLARIFICATION_REQUIRED")?"CLARIFY_NEEDED":null);s.setString(5,"[REDACTED] 여행");s.setString(6,summary);s.setString(7,latency==null?"{}":"{\"backendTotal\":"+latency+"}");s.setObject(8,run);s.executeUpdate();
        }return new Seed(internal,run,e,member);
    }
    private void sql(String text) throws Exception {try(var c=dataSource.getConnection();var s=c.createStatement()){s.execute(text);}}
    private String text(String text) throws Exception {try(var c=dataSource.getConnection();var s=c.createStatement();var r=s.executeQuery(text)){r.next();return r.getString(1);}}
    @Test void kstCohortFirstTurnUnknownCoverageAndMeasuredLatencyHaveExplicitDenominators() throws Exception {
        var prior=seed(start.minusSeconds(1),"COMPLETED","INITIAL_BOARD",true,"{}",20);
        var follow=seed(start.plusSeconds(5),"COMPLETED","CLARIFICATION_REQUIRED",false,"{\"llmUsed\":true}",50);
        sql("UPDATE onmaru.discovery_turns SET exploration_id='"+prior.exploration()+"' WHERE id='"+follow.turn()+"'");
        sql("UPDATE onmaru.discovery_runs SET exploration_id='"+prior.exploration()+"' WHERE id='"+follow.run()+"'");
        seed(start.plusSeconds(3600),"COMPLETED","CLARIFICATION_REQUIRED",false,"{\"llmUsed\":true,\"llmFallback\":false,\"candidateCounts\":{\"retrieved\":0},\"generated\":false}",100);
        seed(start.plusSeconds(7200),"COMPLETED","INITIAL_BOARD",true,"{\"llmUsed\":true,\"llmFallback\":true,\"candidateCounts\":{\"retrieved\":4},\"evidencePassedCount\":2,\"generated\":true}",300);
        seed(start.plusSeconds(10800),"FAILED",null,false,"{}",500);
        seed(start.plusSeconds(14400),"CANCELLED",null,false,"{}",900);
        seed(start.plusSeconds(18000),"QUEUED",null,false,"{}",null);
        seed(start.plusSeconds(21600),"COMPLETED","NO_RESULTS",false,"{}",null);
        var missing=seed(start.plusSeconds(25200),"FAILED",null,false,"{}",null);sql("DELETE FROM onmaru.journey_turn_diagnostics WHERE turn_id='"+missing.turn()+"'");
        seed(start.plusSeconds(86400),"COMPLETED","INITIAL_BOARD",true,"{}",1000);
        var m=store().metrics(start,start.plusSeconds(86400));
        assertThat(m.unknownTermination()).isEqualTo(2);assertThat(m.received()).isEqualTo(8);assertThat(m.diagnosed()).isEqualTo(7);assertThat(m.terminal()).isEqualTo(6);
        assertThat(m.cancelled()).isEqualTo(1);assertThat(m.eligible()).isEqualTo(5);assertThat(m.answerProxy().numerator()).isEqualTo(1);
        assertThat(m.nonAnswerProxy().numerator()).isEqualTo(4);assertThat(m.firstTurns()).isEqualTo(7);
        assertThat(m.firstTurnsObserved()).isEqualTo(5);assertThat(m.firstTurnClarifications()).isEqualTo(1);
        assertThat(m.llmAttempted()).isEqualTo(2);assertThat(m.llmFallback()).isEqualTo(1);assertThat(m.llmUnknown()).isEqualTo(3);
        assertThat(m.latencySamples()).isEqualTo(4);assertThat(m.backendP95Ms()).isCloseTo(470d,org.assertj.core.data.Offset.offset(.01));
        assertThat(m.answerableQueryRate()).isEqualTo("NOT_MEASURED");assertThat(m.funnel()).containsEntry("retrieval_nonempty",1L).containsEntry("generated",1L);
    }
    @Test void failuresExportAndCursorRespectErasurePrivacyAndRetention() throws Exception {
        var a=seed(start.plusSeconds(1),"FAILED",null,false,"{\"rawQuestion\":\"private AI payload\"}",null);
        var b=seed(start.plusSeconds(2),"COMPLETED","CLARIFICATION_REQUIRED",false,"{}",null);
        var rows=store().failures(start,start.plusSeconds(86400),null,1,null);assertThat(rows).singleElement().satisfies(row->assertThat(row.turnId()).isEqualTo(b.turn()));
        var next=store().failures(start,start.plusSeconds(86400),null,1,new com.yrootlab.onmaru.operations.diagnostics.DiagnosticOperationsPort.Position(rows.getFirst().receivedAt(),rows.getFirst().turnId()));
        assertThat(next).singleElement().satisfies(row->{assertThat(row.turnId()).isEqualTo(a.turn());assertThat(row.stageSummary()).isEmpty();});
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(next)).doesNotContain("raw-private","private AI",a.member().toString());
        sql("UPDATE onmaru.journey_turn_diagnostics SET failure_code='UNRECOGNIZED_CODE' WHERE turn_id='"+a.turn()+"'");
        assertThat(store().failures(start,start.plusSeconds(86400),"OTHER",10,null)).singleElement().satisfies(row->assertThat(row.failureCode()).isEqualTo("OTHER"));
        assertThat(store().candidate(a.turn())).isPresent();
        var exported=new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(store().candidate(a.turn()).orElseThrow());
        assertThat(exported).contains("maskedQuery","failureCode").doesNotContain("turnId","runId","hash","raw-private");
        sql("UPDATE onmaru.discovery_explorations SET deleted_at=now() WHERE id='"+a.exploration()+"'");assertThat(store().candidate(a.turn())).isEmpty();
        sql("UPDATE onmaru.identity_members SET status='DELETING' WHERE id='"+b.member()+"'");assertThat(store().candidate(b.turn())).isEmpty();
        assertThat(store().failures(start,start.plusSeconds(86400),null,10,null)).isEmpty();
        var old=seed(now.minus(Duration.ofDays(91)),"FAILED",null,false,"{}",null);assertThat(store().candidate(old.turn())).isEmpty();
        org.assertj.core.api.Assertions.assertThatThrownBy(()->store().failures(start,start.plusSeconds(86400),null,102,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void equalTimestampKeysetAndConcurrentEraseDoNotRepeatOrResurrectExports() throws Exception {
        var a=seed(start.plusSeconds(100),"FAILED",null,false,"{}",null);
        var b=seed(start.plusSeconds(100),"FAILED",null,false,"{}",null);
        var s=store();var first=s.failures(start,start.plusSeconds(86400),null,1,null).getFirst();
        var second=s.failures(start,start.plusSeconds(86400),null,1,new com.yrootlab.onmaru.operations.diagnostics.DiagnosticOperationsPort.Position(first.receivedAt(),first.turnId())).getFirst();
        assertThat(java.util.Set.of(first.turnId(),second.turnId())).containsExactlyInAnyOrder(a.turn(),b.turn());
        sql("UPDATE onmaru.journey_turn_diagnostics SET masked_query=NULL WHERE turn_id='"+b.turn()+"'");assertThat(s.candidate(b.turn())).isEmpty();
        try(var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            var read=pool.submit(()->{gate.await();return s.candidate(a.turn());});
            var erase=pool.submit(()->{gate.await();sql("UPDATE onmaru.discovery_explorations SET deleted_at=now() WHERE id='"+a.exploration()+"'");return true;});
            gate.countDown();read.get(10,TimeUnit.SECONDS);assertThat(erase.get(10,TimeUnit.SECONDS)).isTrue();
        }
        assertThat(s.candidate(a.turn())).isEmpty();
        assertThat(s.failures(start,start.plusSeconds(86400),null,10,null)).extracting(com.yrootlab.onmaru.operations.diagnostics.DiagnosticOperationsPort.Failure::turnId).doesNotContain(a.turn());
    }
    @Test void disabledPolicyCapturesCountsWithoutAnOutboxEvent() {
        var s=store();s.capture(sample(now.minusSeconds(3600)),"HOUR",null,new com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy(false,"disabled",1,.1,null,null,null));
        assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_aggregates")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_alerts")).isZero();
    }
    private com.yrootlab.onmaru.operations.diagnostics.DiagnosticMetrics sample(Instant from) {return new com.yrootlab.onmaru.operations.diagnostics.DiagnosticMetrics(from,from.plusSeconds(3600),10,10,10,0,0,10,0,0,0,0,0,10,2,0,null,null,null,java.util.Map.of());}
    private com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy policy(){return new com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy(true,"test-v1",1,.1,null,null,null);}
    @Test void concurrentOutboxAndLeaseCrashRedeliveryHaveOneLocalEffect() throws Exception {
        var store=store();var metric=sample(now.minusSeconds(3600));
        try(var pool=Executors.newFixedThreadPool(4)) {var tasks=new ArrayList<java.util.concurrent.Callable<Void>>();for(int i=0;i<12;i++)tasks.add(()->{store.capture(metric,"HOUR",null,policy());return null;});for(var f:pool.invokeAll(tasks))f.get();}
        assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_alerts")).isEqualTo(1);
        var first=store.claim(now).orElseThrow();assertThat(store.claim(now)).isEmpty();store.deliverLocally(first);
        var second=store.claim(now.plusSeconds(31)).orElseThrow();assertThat(second.alertId()).isEqualTo(first.alertId());assertThat(second.leaseToken()).isNotEqualTo(first.leaseToken());
        assertThat(store.acknowledge(first,now.plusSeconds(32))).isFalse();store.deliverLocally(second);assertThat(store.acknowledge(second,now.plusSeconds(32))).isTrue();
        assertThat(store.claim(now.plusSeconds(100))).isEmpty();assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_local_receipts")).isEqualTo(1);
        assertThat(text("SELECT metrics::text FROM onmaru.journey_diagnostic_alerts")).doesNotContain("query","member","turnId","runId","hash");
    }
    @Test void retryBackoffIsBoundedAndExpiredRecordsIncludingReceiptsAreRemoved() throws Exception {
        var s=store();s.capture(sample(now.minusSeconds(3600)),"HOUR",null,policy());var time=now;
        for(int i=1;i<=5;i++){var alert=s.claim(time).orElseThrow();assertThat(alert.attempt()).isEqualTo(i);assertThat(s.retry(alert,time)).isTrue();assertThat(s.claim(time)).isEmpty();time=time.plusSeconds(30L<<(i-1));}
        assertThat(s.claim(time.plusSeconds(3600))).isEmpty();assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_alerts WHERE state='DEAD'")).isEqualTo(1);
        var old=now.minus(Duration.ofDays(91));s.capture(sample(old),"HOUR",null,policy());
        var id=java.util.UUID.fromString(text("SELECT id FROM onmaru.journey_diagnostic_alerts WHERE window_start='"+old+"'"));
        s.deliverLocally(new com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertSink.Alert(id,old,com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy.Rule.NON_ANSWER_PROXY_RATE,java.util.Map.of(),java.util.UUID.randomUUID(),1));
        assertThat(s.cleanup(now)).isEqualTo(2);assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_local_receipts")).isZero();
        assertThat(count("SELECT count(*) FROM onmaru.journey_diagnostic_alerts")).isEqualTo(1);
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
