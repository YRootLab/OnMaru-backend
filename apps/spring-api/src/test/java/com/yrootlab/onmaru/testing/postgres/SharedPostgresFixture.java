package com.yrootlab.onmaru.testing.postgres;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import com.yrootlab.onmaru.testing.performance.CiLayerEvidence;

/**
 * One PostgreSQL container and one migrated template database per test JVM.
 * Each test class receives its own database cloned from the template, which avoids
 * starting a container and replaying every Flyway migration for every class.
 */
public final class SharedPostgresFixture {

    private static final DockerImageName IMAGE = DockerImageName.parse("postgis/postgis:17-3.5-alpine@sha256:894f570c0cf0664ed5576a8fd5d5bfb8fb1b19d592885b686c3a88c8bd90c41f");
    private static final int PORT = 5432;
    private static final String USERNAME = "onmaru_test";
    private static final String PASSWORD = "onmaru_test";
    private static final String TEMPLATE = "onmaru_template";

    private static GenericContainer<?> container;

    private SharedPostgresFixture() {
    }

    /** Returns a JDBC URL for a fresh database cloned from the migrated template. */
    public static synchronized String isolatedDatabaseUrl() throws SQLException {
        ensureTemplate();
        String name = "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        try (Connection admin = adminConnection()) {
            admin.createStatement().execute("CREATE DATABASE " + name + " TEMPLATE " + TEMPLATE);
        }
        return jdbcUrl(name);
    }

    private static void ensureTemplate() throws SQLException {
        if (container != null) {
            return;
        }
        container = new GenericContainer<>(IMAGE)
                .withExposedPorts(PORT)
                .withEnv("POSTGRES_DB", "postgres")
                .withEnv("POSTGRES_USER", USERNAME)
                .withEnv("POSTGRES_PASSWORD", PASSWORD)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2));
        CiLayerEvidence.measure("testcontainers", "postgis", container::start);
        try (Connection admin = adminConnection()) {
            admin.createStatement().execute("CREATE DATABASE " + TEMPLATE);
        }
        try (Connection template = DriverManager.getConnection(jdbcUrl(TEMPLATE), USERNAME, PASSWORD)) {
            PostgresTestDatabase.reset(template);
        }
        Flyway flyway = Flyway.configure()
                .dataSource(jdbcUrl(TEMPLATE), USERNAME, PASSWORD)
                .locations("classpath:db/migration/baseline")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
        CiLayerEvidence.measure("flyway", "template_migration", flyway::migrate);
    }

    private static Connection adminConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl("postgres"), USERNAME, PASSWORD);
    }

    private static String jdbcUrl(String database) {
        return "jdbc:postgresql://%s:%d/%s".formatted(container.getHost(), container.getMappedPort(PORT), database);
    }
}
