package com.yrootlab.onmaru.testing.transaction;

import com.yrootlab.onmaru.operations.transaction.ConnectionScope;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharedTransactionRollbackProbeTests {
    @Test
    void fixtureUsesCallerConnectionIdentityAndRollsBackWrites() throws Exception {
        try (var context = SharedTransactionFixtureFactory.open()) {
            DataSource dataSource = context.getBean(DataSource.class);
            ConnectionScope scope = context.getBean(ConnectionScope.class);
            PlatformTransactionManager transactions = context.getBean(PlatformTransactionManager.class);
            Connection[] observed = new Connection[2];
            TransactionTemplate template = new TransactionTemplate(transactions);

            assertThatThrownBy(() -> template.executeWithoutResult(status -> {
                scope.execute(connection -> {
                    observed[0] = connection;
                    try (var statement = connection.createStatement()) {
                        statement.executeUpdate("CREATE TEMP TABLE fixture_rollback_probe (value integer)");
                        statement.executeUpdate("INSERT INTO fixture_rollback_probe VALUES (1)");
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception);
                    }
                    return null;
                });
                scope.execute(connection -> {
                    observed[1] = connection;
                    throw new IllegalStateException("force rollback");
                });
            })).isInstanceOf(IllegalStateException.class);

            assertThat(observed[0]).isSameAs(observed[1]);
            try (Connection connection = DataSourceUtils.getConnection(dataSource)) {
                assertThat(connection.isClosed()).isFalse();
            }
        }
    }
}
