package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.yrootlab.onmaru.persistence.jdbc.JdbcTransactionRunner;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcTransactionRunnerTests {
    private static String databaseUrl;

    private DriverManagerDataSource dataSource;

    @BeforeEach void reset() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        var url = url();
        
        
        dataSource = new DriverManagerDataSource(url, "onmaru_test", "onmaru_test");
    }

    @Test
    void rollsBackEveryWriteWhenTheEnclosingOperationFails() {
        var runner = new JdbcTransactionRunner(dataSource);

        assertThatThrownBy(() -> runner.execute(connection -> {
            try (var statement = connection.prepareStatement("INSERT INTO onmaru.web_idempotency_receipts (subject_id, idempotency_key, method, path, payload_fingerprint, response_status, response_headers, response_body, created_at) VALUES ('member', gen_random_uuid(), 'POST', '/x', 'x', 201, '{}'::jsonb, '{}'::jsonb, now())")) {
                statement.executeUpdate();
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class);

        Long receiptCount = runner.execute(connection -> {
            try (var statement = connection.prepareStatement("SELECT count(*) FROM onmaru.web_idempotency_receipts"); var result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        });
        assertThat(receiptCount).isZero();
    }

    private static String url() { return databaseUrl; }
}
