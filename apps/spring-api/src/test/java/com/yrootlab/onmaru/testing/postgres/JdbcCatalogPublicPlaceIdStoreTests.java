package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.yrootlab.onmaru.catalog.publicid.CatalogPublicPlaceIdConflictException;
import com.yrootlab.onmaru.persistence.catalog.JdbcCatalogPublicPlaceIdStore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcCatalogPublicPlaceIdStoreTests {
    private static String databaseUrl;


    private DataSource dataSource;

    @BeforeEach
    void resetDatabase() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        
        
        dataSource = new DriverManagerDataSource(jdbcUrl(), "onmaru_test", "onmaru_test");
    }

    @Test
    void persistsAStableOneToOnePublicPlaceIdMappingAcrossStoreInstances() throws Exception {
        var firstPlaceId = UUID.randomUUID();
        var secondPlaceId = UUID.randomUUID();
        seedPlaceIdentity(firstPlaceId);
        seedPlaceIdentity(secondPlaceId);

        var store = new JdbcCatalogPublicPlaceIdStore(dataSource);
        store.register("p-jeonju-hanok-village", firstPlaceId);
        store.register("p-jeonju-hanok-village", firstPlaceId);

        var reloadedStore = new JdbcCatalogPublicPlaceIdStore(dataSource);
        assertThat(reloadedStore.findPlaceId("p-jeonju-hanok-village")).contains(firstPlaceId);
        assertThatThrownBy(() -> reloadedStore.register("p-jeonju-hanok-village", secondPlaceId))
                .isInstanceOf(CatalogPublicPlaceIdConflictException.class);
        assertThatThrownBy(() -> reloadedStore.register("p-another-name", firstPlaceId))
                .isInstanceOf(CatalogPublicPlaceIdConflictException.class);
    }

    private void seedPlaceIdentity(UUID placeId) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO onmaru.catalog_place_identity (id, created_at)
                     VALUES (?, ?)
                     """)) {
            statement.setObject(1, placeId);
            statement.setObject(2, OffsetDateTime.of(2026, 9, 24, 0, 0, 0, 0, ZoneOffset.UTC));
            statement.executeUpdate();
        }
    }

    private static String jdbcUrl() {
        return databaseUrl;
    }
}
