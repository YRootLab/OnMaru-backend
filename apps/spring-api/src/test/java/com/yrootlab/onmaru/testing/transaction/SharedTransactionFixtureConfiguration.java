package com.yrootlab.onmaru.testing.transaction;

import com.yrootlab.onmaru.journey.worker.JourneyIntentConsumer;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerQueue;
import com.yrootlab.onmaru.operations.admission.AdmissionStore;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.operations.credit.JourneyRunCreditProjectionReader;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;
import com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyIntentConsumer;
import com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyWorkerQueue;
import com.yrootlab.onmaru.persistence.operations.admission.JdbcAdmissionStore;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyRunCreditProjectionReader;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcMonthlyCreditLedger;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.time.Clock;

/** Explicit PostgreSQL fixture for the shared admission/ledger/intent transaction lane. */
@TestConfiguration(proxyBeanMethods = false)
public class SharedTransactionFixtureConfiguration {
    private static final int POSTGRES_PORT = 5432;
    private static final GenericContainer<?> POSTGRES = new GenericContainer<>(
            DockerImageName.parse("postgis/postgis:17-3.5-alpine"))
            .withExposedPorts(POSTGRES_PORT)
            .withEnv("POSTGRES_DB", "onmaru_test")
            .withEnv("POSTGRES_USER", "onmaru_test")
            .withEnv("POSTGRES_PASSWORD", "onmaru_test")
            .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2));

    static {
        com.yrootlab.onmaru.testing.performance.CiLayerEvidence.measure("testcontainers", "postgres", POSTGRES::start);
    }

    @Bean
    @Primary
    DataSource fixtureDataSource() {
        return new DriverManagerDataSource(jdbcUrl(), "onmaru_test", "onmaru_test");
    }

    @Bean
    Flyway fixtureFlyway(DataSource dataSource) {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration/baseline")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
        com.yrootlab.onmaru.testing.performance.CiLayerEvidence.measure("flyway", "migration_contract", flyway::migrate);
        return flyway;
    }

    @Bean
    PlatformTransactionManager fixtureTransactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    /** The caller owns the transaction and connection lifecycle; this scope never closes either. */
    @Bean
    ConnectionScope callerOwnedConnectionScope(DataSource dataSource) {
        return new ConnectionScope() {
            @Override
            public <T> T execute(java.util.function.Function<Connection, T> work) {
                return work.apply(DataSourceUtils.getConnection(dataSource));
            }
        };
    }

    @Bean
    Clock fixtureClock() {
        return Clock.systemUTC();
    }

    @Bean
    @Primary
    AdmissionStore fixtureAdmissionStore(DataSource dataSource) {
        return new JdbcAdmissionStore(dataSource);
    }

    @Bean
    @Primary
    MonthlyCreditLedger fixtureMonthlyCreditLedger(DataSource dataSource, Clock clock) {
        return new JdbcMonthlyCreditLedger(dataSource, clock);
    }

    @Bean
    @Primary
    JourneyCreditTransactionCoordinator fixtureCreditCoordinator(DataSource dataSource, Clock clock) {
        return new JdbcJourneyCreditTransactionCoordinator(dataSource, clock);
    }

    @Bean
    @Primary
    JourneyWorkerQueue fixtureJourneyWorkerQueue(DataSource dataSource, Clock clock) {
        return new JdbcJourneyWorkerQueue(dataSource, clock);
    }

    @Bean
    @Primary
    JourneyIntentConsumer fixtureJourneyIntentConsumer(DataSource dataSource, Clock clock) {
        return new JdbcJourneyIntentConsumer(dataSource, clock);
    }

    @Bean
    @Primary
    JourneyRunCreditProjectionReader fixtureCreditProjectionReader(DataSource dataSource) {
        return new JdbcJourneyRunCreditProjectionReader(dataSource);
    }

    public static String jdbcUrl() {
        return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(POSTGRES_PORT) + "/onmaru_test";
    }
}
