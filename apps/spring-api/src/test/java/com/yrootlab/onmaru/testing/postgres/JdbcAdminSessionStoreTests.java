package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.yrootlab.onmaru.admin.auth.AdminSession;
import com.yrootlab.onmaru.persistence.admin.JdbcAdminSessionStore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcAdminSessionStoreTests {
    private static String databaseUrl;


    private DataSource dataSource;

    @BeforeEach
    void resetDatabase() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        
        
        dataSource = new DriverManagerDataSource(jdbcUrl(), "onmaru_test", "onmaru_test");
    }

    @Test
    void savesAndReloadsSessionTimestampsInPostgres() throws Exception {
        var adminId = UUID.randomUUID();
        seedAdmin(adminId);
        var createdAt = Instant.parse("2026-10-03T09:31:41Z");
        var session = session("a", adminId, createdAt);

        var store = new JdbcAdminSessionStore(dataSource);
        store.save(session);

        assertThat(store.findByTokenHash(session.tokenHash())).contains(session);
    }

    @Test
    void rotatesSessionTimestampsInPostgres() throws Exception {
        var adminId = UUID.randomUUID();
        seedAdmin(adminId);
        var createdAt = Instant.parse("2026-10-03T09:31:41Z");
        var rotatedAt = createdAt.plusSeconds(60);
        var current = session("a", adminId, createdAt);
        var replacement = session("b", adminId, rotatedAt);
        var rotatedCurrent = current.rotatedTo(replacement.tokenHash(), rotatedAt);
        var store = new JdbcAdminSessionStore(dataSource);
        store.save(current);

        store.replace(rotatedCurrent, replacement);

        assertThat(store.findByTokenHash(current.tokenHash())).contains(rotatedCurrent);
        assertThat(store.findByTokenHash(replacement.tokenHash())).contains(replacement);
    }

    @Test
    void revokesSessionTimestampInPostgres() throws Exception {
        var adminId = UUID.randomUUID();
        seedAdmin(adminId);
        var createdAt = Instant.parse("2026-10-03T09:31:41Z");
        var revokedAt = createdAt.plusSeconds(60);
        var session = session("a", adminId, createdAt);
        var store = new JdbcAdminSessionStore(dataSource);
        store.save(session);

        store.revoke(session.tokenHash(), revokedAt);

        assertThat(store.findByTokenHash(session.tokenHash()))
                .contains(new AdminSession(
                        session.tokenHash(), adminId, createdAt, revokedAt,
                        session.expiresAt(), revokedAt, null));
    }

    private static AdminSession session(String hashCharacter, UUID adminId, Instant createdAt) {
        return new AdminSession(
                hashCharacter.repeat(64),
                adminId,
                createdAt,
                createdAt,
                createdAt.plusSeconds(14 * 24 * 60 * 60),
                null,
                null);
    }

    private void seedAdmin(UUID adminId) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO onmaru.identity_admin_accounts
                         (id, email, password_hash, nickname, role, status)
                     VALUES (?, 'admin-session@example.com', 'hash', 'Admin', 'ADMIN', 'ACTIVE')
                     """)) {
            statement.setObject(1, adminId);
            statement.executeUpdate();
        }
    }

    private static String jdbcUrl() {
        return databaseUrl;
    }
}
