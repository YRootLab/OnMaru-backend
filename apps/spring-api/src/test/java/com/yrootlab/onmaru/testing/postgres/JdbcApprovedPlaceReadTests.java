package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.catalog.application.query.journey.ApprovedPlaceLookupItem;
import com.yrootlab.onmaru.journey.worker.JourneyCandidate;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerRequest;
import com.yrootlab.onmaru.persistence.catalog.journey.JdbcJourneyCandidateProvider;
import com.yrootlab.onmaru.persistence.catalog.journey.JdbcPlaceQueryAdapter;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcApprovedPlaceReadTests {

    private static final String USERNAME = "onmaru_test";
    private static final String PASSWORD = "onmaru_test";
    private static String databaseUrl;

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 11, 9, 0, 0, 0, 0, ZoneOffset.UTC);
    private DataSource dataSource;

    @BeforeAll
    static void startPostgres() {
    }

    @AfterAll
    static void stopPostgres() {
    }

    @BeforeEach
    void resetDatabase() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        dataSource = new DriverManagerDataSource(jdbcUrl(), USERNAME, PASSWORD);
        var jeonju = UUID.randomUUID();
        var seoul = UUID.randomUUID();
        var activeRevision = UUID.randomUUID();
        var inactiveRevision = UUID.randomUUID();
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            region(connection, jeonju, "kr-45-jeonju", "전주시");
            region(connection, seoul, "kr-11-jongno", "종로구");
            revision(connection, activeRevision, true);
            revision(connection, inactiveRevision, false);
            place(connection, activeRevision, jeonju, "p-hanok-a", "가 한옥", "HANOK_VILLAGE", "ACTIVE");
            place(connection, activeRevision, jeonju, "p-cafe-b", "나 카페", "CAFE", "ACTIVE");
            place(connection, activeRevision, jeonju, "p-hidden-c", "다 숨김", "HANOK_VILLAGE", "HIDDEN");
            place(connection, activeRevision, seoul, "p-seoul-d", "라 서울", "HANOK_VILLAGE", "ACTIVE");
            place(connection, inactiveRevision, jeonju, "p-old-e", "마 이전", "HANOK_VILLAGE", "ACTIVE");
            connection.commit();
        }
    }

    @Test
    void fallbackUsesCompleteAddressOnlyForUnmappedPlacesAndRanksHanokFirst() throws Exception {
        try (var c = dataSource.getConnection(); var sql = c.createStatement()) {
            sql.executeUpdate("""
                    INSERT INTO onmaru.catalog_regions(id, code, name, level, active)
                    VALUES (gen_random_uuid(), 'test-province', '경상북도', 'SIDO', true)
                    """);
            sql.executeUpdate("""
                    UPDATE onmaru.catalog_regions SET name = '경주시',
                      parent_id = (SELECT id FROM onmaru.catalog_regions WHERE code = 'test-province')
                    WHERE code = 'kr-45-jeonju'
                    """);
            sql.executeUpdate("""
                    UPDATE onmaru.catalog_place_versions SET address = '경상북도 경주시 교촌길',
                      region_id = CASE WHEN name = '라 서울' THEN region_id ELSE NULL END
                    """);
            sql.executeUpdate("UPDATE onmaru.catalog_place_versions SET name='가가 카페' WHERE name='나 카페'");
            var provider = new JdbcJourneyCandidateProvider(dataSource);
            var payload = provider.retrieve(new JourneyWorkerRequest(UUID.randomUUID(), null, "actor", 1,
                    "corpus", "kr-45-jeonju", "한옥", 0, "req", "trace", NOW.plusSeconds(20).toInstant()));
            assertThat(payload.candidates()).extracting(JourneyCandidate::ref).containsExactly("p-hanok-a", "p-cafe-b");
            sql.executeUpdate("UPDATE onmaru.catalog_place_versions SET address='경상북도 경주시외길'");
            assertThat(new JdbcPlaceQueryAdapter(dataSource).lookupApprovedPlaces("kr-45-jeonju", null, 5)).isEmpty();
        }
    }

    @Test
    void lookupReturnsOnlyActivePublicIdsInTheRequestedRegionAndCategory() {
        var all = new JdbcPlaceQueryAdapter(dataSource).lookupApprovedPlaces("kr-45-jeonju", null, 5);
        assertThat(all).extracting(ApprovedPlaceLookupItem::placeId).containsExactly("p-hanok-a", "p-cafe-b");

        var hanok = new JdbcPlaceQueryAdapter(dataSource).lookupApprovedPlaces("kr-45-jeonju", "HANOK_VILLAGE", 5);
        assertThat(hanok).extracting(ApprovedPlaceLookupItem::placeId).containsExactly("p-hanok-a");
        assertThat(hanok.getFirst().regionCode()).isEqualTo("kr-45-jeonju");
        assertThat(hanok.getFirst().latitude()).isEqualTo(35.8151);
    }

    @Test
    void lookupIsBoundedToFiveAndNeverExposesInternalIdentity() {
        var items = new JdbcPlaceQueryAdapter(dataSource).lookupApprovedPlaces(null, null, 50);
        assertThat(items.size()).isLessThanOrEqualTo(5);
        assertThat(items).allSatisfy(item -> assertThat(item.placeId()).matches("p-[a-z0-9-]+"));
    }

    @Test
    void candidateProviderSuppliesRegionScopedCandidatesFromTheActiveRevision() {
        var provider = new JdbcJourneyCandidateProvider(dataSource);
        var payload = provider.retrieve(new JourneyWorkerRequest(UUID.randomUUID(), UUID.randomUUID(), "actor", 1,
                "corpus-rev-1", "kr-45-jeonju", "query", 0, "req-1", "0af7651916cd43dd8448eb211c80319c",
                NOW.plusSeconds(20).toInstant()));

        assertThat(payload.datasetRevision()).isEqualTo("corpus-rev-1");
        assertThat(payload.candidates()).extracting(JourneyCandidate::ref).containsExactly("p-hanok-a", "p-cafe-b");
    }

    @Test
    void lookupAndCandidatesExcludeStagedRevisionsEvenWhenActive() throws Exception {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("UPDATE onmaru.catalog_dataset_revisions SET status = 'STAGING'");
        }

        assertThat(new JdbcPlaceQueryAdapter(dataSource).lookupApprovedPlaces("kr-45-jeonju", null, 5)).isEmpty();
        var provider = new JdbcJourneyCandidateProvider(dataSource);
        var payload = provider.retrieve(new JourneyWorkerRequest(UUID.randomUUID(), UUID.randomUUID(), "actor", 1,
                "corpus-rev-1", "kr-45-jeonju", "query", 0, "req-1", "0af7651916cd43dd8448eb211c80319c",
                NOW.plusSeconds(20).toInstant()));
        assertThat(payload.candidates()).isEmpty();
    }

    @Test
    void lookupAppliesAllowedAndExcludedPlaceIdsBeforeSqlLimit() throws Exception {
        var jeonjuId = regionId("kr-45-jeonju");
        var activeRev = activeRevisionId();
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            place(connection, activeRev, jeonjuId, "p-hanok-f", "다2 한옥", "HANOK_VILLAGE", "ACTIVE");
            place(connection, activeRev, jeonjuId, "p-hanok-g", "라2 한옥", "HANOK_VILLAGE", "ACTIVE");
            place(connection, activeRev, jeonjuId, "p-hanok-h", "마2 한옥", "HANOK_VILLAGE", "ACTIVE");
            connection.commit();
        }

        var adapter = new JdbcPlaceQueryAdapter(dataSource);
        var excludedFirst = adapter.lookupApprovedPlaces(
                "kr-45-jeonju", null, null, List.of("p-hanok-a", "p-cafe-b"), 2);
        assertThat(excludedFirst).extracting(ApprovedPlaceLookupItem::placeId)
                .containsExactly("p-hanok-f", "p-hanok-g");

        var allowedTail = adapter.lookupApprovedPlaces(
                "kr-45-jeonju", null, List.of("p-hanok-g", "p-hanok-h"), List.of("p-hanok-g"), 2);
        assertThat(allowedTail).extracting(ApprovedPlaceLookupItem::placeId)
                .containsExactly("p-hanok-h");

        assertThat(adapter.lookupApprovedPlaces("kr-45-jeonju", null, List.of(), null, 5)).isEmpty();
    }

    @Test
    void candidateProviderExcludesPersistedExplorationExcludedRefs() throws Exception {
        var memberId = UUID.randomUUID();
        var explorationId = UUID.randomUUID();
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("INSERT INTO onmaru.identity_members (id, status, created_at) VALUES ('%s', 'ACTIVE', CURRENT_TIMESTAMP)".formatted(memberId));
            statement.execute("""
                    INSERT INTO onmaru.discovery_explorations (
                        id, owner_member_id, state_version, pinned_refs, excluded_refs, created_at, updated_at
                    ) VALUES ('%s', '%s', 1, '[]'::jsonb, '[{"type":"PLACE","id":"p-hanok-a"}]'::jsonb, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """.formatted(explorationId, memberId));
        }

        var provider = new JdbcJourneyCandidateProvider(dataSource);
        var payload = provider.retrieve(new JourneyWorkerRequest(UUID.randomUUID(), explorationId, "member:" + memberId, 1,
                "corpus-rev-1", "kr-45-jeonju", "query", 1, "req-2", "0af7651916cd43dd8448eb211c80319c",
                NOW.plusSeconds(20).toInstant()));

        assertThat(payload.candidates()).extracting(JourneyCandidate::ref).containsExactly("p-cafe-b");
    }

    @Test
    void walkKeepsVillagesAheadOfHousesAndSeparatesCafesBeforeLimit() throws Exception {
        var seoul = regionId("kr-11-jongno");
        var revision = activeRevisionId();
        try (var c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            place(c, revision, seoul, "p-village", "북촌한옥마을", "HISTORIC_SITE", "ACTIVE");
            place(c, revision, seoul, "p-house", "가 가옥", "HANOK", "ACTIVE");
            place(c, revision, seoul, "p-palace", "경복궁", "HISTORIC_SITE", "ACTIVE");
            place(c, revision, seoul, "p-stay", "가 고택", "HANOK_STAY", "ACTIVE");
            place(c, revision, regionId("kr-45-jeonju"), "p-other", "전주한옥마을", "HISTORIC_SITE", "ACTIVE");
            for (int i = 0; i < 13; i++) {
                place(c, revision, seoul, "p-cafe-" + i, "가 한옥마을 카페" + i, "HANOK_CAFE", "ACTIVE");
            }
            c.commit();
        }
        assertThat(candidates("비오는날 조용한 한옥 산책하고싶어 서울쪽이면 좋아."))
                .containsExactly("p-village", "p-house");
        assertThat(candidates("서울 한옥 마을 추천")).containsExactly("p-village");
        assertThat(candidates("서울 한옥 카페 4곳")).hasSize(12).allMatch(id -> id.startsWith("p-cafe-"));
    }

    private List<String> candidates(String query) {
        return new JdbcJourneyCandidateProvider(dataSource).retrieve(new JourneyWorkerRequest(
                UUID.randomUUID(), null, "actor", 1, "corpus", "kr-11-jongno", query, 0,
                "req", "trace", NOW.plusSeconds(20).toInstant())).candidates().stream()
                .map(JourneyCandidate::ref).toList();
    }

    private UUID regionId(String code) throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT id FROM onmaru.catalog_regions WHERE code = ?")) {
            statement.setString(1, code);
            try (var rs = statement.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    private UUID activeRevisionId() throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT revision_id FROM onmaru.catalog_active_datasets WHERE dataset = 'kto-korean-tour'")) {
            try (var rs = statement.executeQuery()) {
                rs.next();
                return (UUID) rs.getObject(1);
            }
        }
    }

    private static void region(Connection connection, UUID id, String code, String name) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO onmaru.catalog_regions (id, code, name, level, active) VALUES (?, ?, ?, 'SIGUNGU', true)")) {
            statement.setObject(1, id);
            statement.setString(2, code);
            statement.setString(3, name);
            statement.executeUpdate();
        }
    }

    private static void revision(Connection connection, UUID id, boolean active) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO onmaru.catalog_dataset_revisions (id, dataset, status, fetched_at, published_at) VALUES (?, 'kto-korean-tour', 'PUBLISHED', ?, ?)")) {
            statement.setObject(1, id);
            statement.setObject(2, NOW);
            statement.setObject(3, NOW);
            statement.executeUpdate();
        }
        if (active) {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO onmaru.catalog_active_datasets (dataset, revision_id, activated_at) VALUES ('kto-korean-tour', ?, ?)")) {
                statement.setObject(1, id);
                statement.setObject(2, NOW);
                statement.executeUpdate();
            }
        }
    }

    private static void place(Connection connection, UUID revision, UUID region, String publicId, String name,
                              String category, String status) throws SQLException {
        var identity = UUID.randomUUID();
        var source = UUID.randomUUID();
        try (var statement = connection.prepareStatement("INSERT INTO onmaru.catalog_place_identity (id, created_at) VALUES (?, ?)")) {
            statement.setObject(1, identity);
            statement.setObject(2, NOW);
            statement.executeUpdate();
        }
        try (var statement = connection.prepareStatement(
                "INSERT INTO onmaru.catalog_place_public_ids (public_id, place_id, created_at) VALUES (?, ?, ?)")) {
            statement.setString(1, publicId);
            statement.setObject(2, identity);
            statement.setObject(3, NOW);
            statement.executeUpdate();
        }
        try (var statement = connection.prepareStatement(
                "INSERT INTO onmaru.catalog_place_sources (id, place_id, provider, dataset, external_id, language, fetched_at) VALUES (?, ?, 'KTO', 'kto-korean-tour', ?, 'ko', ?)")) {
            statement.setObject(1, source);
            statement.setObject(2, identity);
            statement.setString(3, publicId);
            statement.setObject(4, NOW);
            statement.executeUpdate();
        }
        try (var statement = connection.prepareStatement("""
                INSERT INTO onmaru.catalog_place_versions (
                    revision_id, place_id, source_ref_id, region_id, name, category, address, location,
                    overview, visit_review_eligible, status, normalized_hash
                ) VALUES (?, ?, ?, ?, ?, ?, '전주시 완산구',
                          ST_SetSRID(ST_MakePoint(127.1530, 35.8151), 4326)::geography,
                          '개요', true, ?::onmaru.catalog_place_status, 'hash')
                """)) {
            statement.setObject(1, revision);
            statement.setObject(2, identity);
            statement.setObject(3, source);
            statement.setObject(4, region);
            statement.setString(5, name);
            statement.setString(6, category);
            statement.setString(7, status);
            statement.executeUpdate();
        }
    }

    private static String jdbcUrl() {
        return databaseUrl;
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
