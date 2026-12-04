package com.yrootlab.onmaru.testing.transaction;

import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import com.yrootlab.onmaru.persistence.jdbc.JdbcTransactionRunner;
import com.yrootlab.onmaru.persistence.web.JdbcIdempotencyStore;
import com.yrootlab.onmaru.web.common.idempotency.IdempotencyService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.time.Clock;

/**
 * JDBC-only identity/idempotency adapters for the isolated HTTP acceptance context.
 * The production application deliberately keeps its non-production profile in-memory;
 * this fixture makes the persistence boundary explicit without changing production wiring.
 */
@TestConfiguration(proxyBeanMethods = false)
public class JdbcHttpAcceptanceFixtureConfiguration {
    @Bean
    @Primary
    JdbcTransactionRunner jdbcAcceptanceTransactionRunner(DataSource dataSource) {
        return new JdbcTransactionRunner(dataSource);
    }

    @Bean
    @Primary
    JdbcIdentityStore jdbcAcceptanceIdentityStore(DataSource dataSource) {
        return new JdbcIdentityStore(dataSource);
    }

    @Bean
    @Primary
    JdbcIdempotencyStore jdbcAcceptanceIdempotencyStore(
            DataSource dataSource, JdbcTransactionRunner transactions) {
        return new JdbcIdempotencyStore(dataSource, transactions);
    }

    @Bean
    @Primary
    IdempotencyService jdbcAcceptanceIdempotencyService(
            JdbcIdempotencyStore store, Clock clock) {
        return new IdempotencyService(store, clock);
    }
}
