package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.yrootlab.onmaru.admin.auth.AdminAccountStatus;
import com.yrootlab.onmaru.persistence.admin.JdbcAdminAccountStore;
import com.yrootlab.onmaru.persistence.admin.JdbcAdminTokenValidityStore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcAdminTokenValidityStoreTests {
    private static String databaseUrl;


    private DataSource dataSource;

    @BeforeEach
    void resetDatabase() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        
        
        dataSource = new DriverManagerDataSource(jdbcUrl(), "onmaru_test", "onmaru_test");
    }

    @Test
    void disablingAdminAtomicallyAdvancesTokenValidityBoundaryToNextEpochSecond() throws Exception {
        UUID adminId = UUID.randomUUID();
        seedAdmin(adminId);
        var changedAt = Instant.parse("2026-10-06T00:00:00.500Z");

        new JdbcAdminAccountStore(dataSource).changeStatus(adminId, AdminAccountStatus.DISABLED, changedAt);

        var validity = new JdbcAdminTokenValidityStore(dataSource).findByAdminId(adminId).orElseThrow();
        assertThat(validity.status()).isEqualTo(AdminAccountStatus.DISABLED);
        assertThat(validity.tokensValidAfter()).isEqualTo(Instant.parse("2026-10-06T00:00:01Z"));
    }

    @Test
    void activeAdminDefaultsToUnboundedPastTokenValidity() throws Exception {
        UUID adminId = UUID.randomUUID();
        seedAdmin(adminId);

        var validity = new JdbcAdminTokenValidityStore(dataSource).findByAdminId(adminId).orElseThrow();

        assertThat(validity.status()).isEqualTo(AdminAccountStatus.ACTIVE);
        assertThat(validity.tokensValidAfter()).isEqualTo(Instant.MIN);
    }

    private void seedAdmin(UUID adminId) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO onmaru.identity_admin_accounts
                         (id, email, password_hash, nickname, role, status)
                     VALUES (?, 'validity@example.com', 'hash', 'Admin', 'ADMIN', 'ACTIVE')
                     """)) {
            statement.setObject(1, adminId);
            statement.executeUpdate();
        }
    }

    private static String jdbcUrl() {
        return databaseUrl;
    }
}
