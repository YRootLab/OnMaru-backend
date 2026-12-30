package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.yrootlab.onmaru.persistence.jdbc.JdbcTransactionRunner;
import com.yrootlab.onmaru.persistence.stamp.JdbcCheckInPlaceLookup;
import com.yrootlab.onmaru.persistence.stamp.JdbcStampStore;
import com.yrootlab.onmaru.persistence.stamp.JdbcStampRewards;
import com.yrootlab.onmaru.stamp.StampRewards;
import java.util.List;
import com.yrootlab.onmaru.persistence.web.JdbcIdempotencyStore;
import com.yrootlab.onmaru.stamp.CheckInCommand;
import com.yrootlab.onmaru.stamp.CheckInPlaceNotFoundException;
import com.yrootlab.onmaru.stamp.CheckInRateLimitedException;
import com.yrootlab.onmaru.stamp.OutsideCheckInRadiusException;
import com.yrootlab.onmaru.stamp.StampService;
import com.yrootlab.onmaru.stamp.VerifiedPlace;
import com.yrootlab.onmaru.web.common.idempotency.IdempotencyCommand;
import com.yrootlab.onmaru.web.common.idempotency.IdempotentResponse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcStampStoreTests {
    private static String databaseUrl;


    private static final Instant NOW = Instant.parse("2026-09-26T02:30:00Z");
    private DataSource dataSource;
    private UUID memberId;

    @BeforeEach
    void resetDatabase() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        
        
        dataSource = new DriverManagerDataSource(jdbcUrl(), "onmaru_test", "onmaru_test");
        memberId = UUID.randomUUID();
        seedMember(memberId);
    }

    @Test
    void appVisitsUseKoreanDaysAndShareCreditWithOtherActivities() throws Exception {
        var rewards = new JdbcStampRewards(new JdbcTransactionRunner(dataSource));
        var midnight = Instant.parse("2026-12-30T15:00:00Z");
        assertThat(rewards.visit(memberId, midnight.minusSeconds(1)).visitDays()).isEqualTo(1);
        assertThat(rewards.visit(memberId, midnight.minusMillis(1)).visitDays()).isEqualTo(1);
        assertThat(rewards.visit(memberId, midnight).visitDays()).isEqualTo(2);
        try (var c = dataSource.getConnection(); var p = c.prepareStatement(
                "SELECT onmaru.stamp_credit_day(?,'REVIEW_CREATE','review-test',?)")) {
            p.setObject(1, memberId);
            p.setObject(2, midnight.atOffset(ZoneOffset.UTC));
            p.execute();
        }
        var reread = new JdbcStampRewards(new JdbcTransactionRunner(dataSource)).progress(memberId, midnight);
        assertThat(reread.visitDays()).isEqualTo(2);
        assertThat(reread.creditedToday()).isTrue();
        assertThat(count("onmaru.stamp_awards")).isZero();
        assertThat(rewards.visit(memberId, midnight.plusSeconds(2 * 86400L)).visitDays()).isEqualTo(3);
    }

    @Test
    void concurrentAppVisitsCreditOnlyOneDayAndKeepMembersSeparate() throws Exception {
        var rewards = new JdbcStampRewards(new JdbcTransactionRunner(dataSource));
        try (var executor = Executors.newFixedThreadPool(4)) {
            var gate = new CountDownLatch(1);
            var calls = java.util.stream.IntStream.range(0, 8).mapToObj(i -> executor.submit(() -> {
                gate.await();
                return rewards.visit(memberId, NOW);
            })).toList();
            gate.countDown();
            for (var call : calls) assertThat(call.get(20, TimeUnit.SECONDS).visitDays()).isEqualTo(1);
        }
        UUID other = UUID.randomUUID();
        seedMember(other);
        assertThat(rewards.progress(other, NOW).visitDays()).isZero();
        assertThat(rewards.visit(other, NOW).visitDays()).isEqualTo(1);
        assertThat(rewards.progress(memberId, NOW).visitDays()).isEqualTo(1);
    }

    @Test
    void resolvesPublishedHanokWithoutBoundaryForBothPreviewAndCheckIn() throws Exception {
        seedPlace("p-tourapi-2607787", "kr-45-jeonju", "HANOK_STAY", 35.812584, 127.154325, true);
        seedPlace("p-tourapi-2603884", "kr-11-jongno", "HANOK_STAY", 37.582603, 126.987073, true);
        seedPlace("p-invalid", "kr-11-jongno", "HANOK", 37.582603, 126.987073, true);
        seedPlace("p-cafe", "kr-11-jongno", "CAFE", 37.582603, 126.987073, true);
        try (var c = dataSource.getConnection(); var q = c.createStatement()) {
            q.executeUpdate("""
                    UPDATE onmaru.catalog_place_versions SET region_id=NULL, address=CASE name
                        WHEN 'p-tourapi-2607787' THEN '전북특별자치도 전주시 완산구 향교길 85-11 (교동)'
                        WHEN 'p-invalid' THEN '서울특별시 종로구청길 1'
                        ELSE '서울특별시 종로구 계동6길 3 (계동)' END
                    WHERE name IN ('p-tourapi-2607787','p-tourapi-2603884','p-invalid','p-cafe')
                    """);
        }
        var tx = new JdbcTransactionRunner(dataSource);
        var preview = new JdbcStampRewards(tx).eligibility(
                List.of("p-tourapi-2607787", "p-tourapi-2603884", "p-invalid", "p-cafe")).items();
        assertThat(preview.getFirst().regionCodes()).containsExactly("stamp_jeonju");
        assertThat(preview.get(1).regionCodes()).containsExactly("stamp_bukchon");
        assertThat(preview.get(2).eligible()).isFalse();
        assertThat(preview.get(3).eligible()).isFalse();
        var lookup = new JdbcCheckInPlaceLookup(dataSource, tx);
        assertThat(lookup.verify("p-invalid", 37.582603, 126.987073)).isEmpty();
        assertThat(lookup.verify("p-cafe", 37.582603, 126.987073)).isEmpty();
        var service = new StampService(lookup, new JdbcStampStore(dataSource, tx), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> service.checkIn(memberId,
                new CheckInCommand("p-tourapi-2607787", 37.582603, 126.987073, 10)))
                .isInstanceOf(OutsideCheckInRadiusException.class);
        var result = service.checkIn(memberId, new CheckInCommand("p-tourapi-2607787", 35.812584, 127.154325, 10));
        assertThat(result.newAwards()).extracting("code").containsExactly("stamp_jeonju");
    }

    @Test
    void milestoneTransitionsAndSlotRemovalAreIsolatedByMember() throws Exception {
        var store = new JdbcStampRewards(new JdbcTransactionRunner(dataSource));
        var other = UUID.randomUUID();
        seedMember(other);
        try (var c = dataSource.getConnection(); var p = c.prepareStatement("""
                SELECT onmaru.stamp_credit_day(?, 'CHECK_IN', i::text, ?::timestamptz-i*interval '1 day')
                FROM generate_series(1,?) i
                """)) {
            p.setObject(1, memberId);
            p.setObject(2, NOW.atOffset(ZoneOffset.UTC));
            for (int days : List.of(29, 30, 89, 90, 119, 120)) {
                p.setInt(3, days);
                p.execute();
                var progress = store.progress(memberId, NOW);
                assertThat(progress.visitDays()).isEqualTo(days);
                assertThat(progress.creditedToday()).isFalse();
                for (var gift : progress.rewards()) {
                    assertThat(gift.state()).isEqualTo(days < gift.requiredDays() ? "LOCKED" : "AVAILABLE");
                }
            }
        }
        store.change(memberId, StampRewards.Change.claim("smile_profile", true), NOW);
        store.change(memberId, StampRewards.Change.claim("hanok_cover", false), NOW);
        var cover = StampRewards.Change.select("COVER", "hanok_cover");
        store.change(memberId, cover, NOW);
        assertThatThrownBy(() -> store.change(other, cover, NOW)).hasMessage("NOT_CLAIMED");
        assertThat(store.progress(other, NOW).visitDays()).isZero();
        assertThatThrownBy(() -> store.change(memberId, StampRewards.Change.claim("travel_postcard", true), NOW))
                .hasMessage("SLOT_MISMATCH");
        assertThat(store.change(memberId, StampRewards.Change.claim("travel_postcard", false), NOW).created()).isTrue();
        for (int i = 0; i < 2; i++) {
            store.change(memberId, StampRewards.Change.select("PROFILE", null), NOW);
        }
        var saved = new JdbcStampRewards(new JdbcTransactionRunner(dataSource)).progress(memberId, NOW);
        assertThat(saved.gift("hanok_cover").equipped()).isTrue();
        assertThat(saved.gift("smile_profile").equipped()).isFalse();
        assertThat(saved.rewards()).allMatch(g -> g.state().equals("CLAIMED"));
    }

    @Test
    void playbackAcrossKoreanMidnightCountsDistinctSessionsOnly() {
        var store = new JdbcStampRewards(new JdbcTransactionRunner(dataSource));
        var midnight = Instant.parse("2026-10-01T15:00:00Z");
        var first = UUID.randomUUID();
        store.listen(memberId, first, "story", 0, 10, midnight.minusSeconds(10));
        store.listen(memberId, first, "story", 9, 10, midnight.minusSeconds(1));
        store.listen(memberId, first, "story", 10, 10, midnight);
        assertThat(store.progress(memberId, midnight).creditedToday()).isFalse();
        var second = UUID.randomUUID();
        store.listen(memberId, second, "story", 0, 10, midnight);
        assertThatThrownBy(() -> store.listen(memberId, first, "story", 10, 10, midnight.plusSeconds(2)))
                .hasMessage("PLAYBACK_RESTART");
        store.listen(memberId, second, "story", 9, 10, midnight.plusSeconds(9));
        assertThat(store.progress(memberId, midnight.plusSeconds(9)).visitDays()).isEqualTo(2);
    }

    @Test
    void sameDayAudioCheckInAndPlaybackBoundaries() throws Exception {
        var tx = new JdbcTransactionRunner(dataSource);
        var store = new JdbcStampRewards(tx);
        var session = UUID.randomUUID();
        store.listen(memberId, session, "story", 0, 20, NOW);
        assertThatThrownBy(() -> store.listen(memberId, session, "story", 18, 20, NOW.plusSeconds(1)))
                .hasMessage("PLAYBACK_RESTART");
        assertThat(store.listen(memberId, session, "story", 18, 20, NOW.plusSeconds(18)).completed()).isTrue();
        assertThat(store.progress(memberId, NOW).creditedToday()).isTrue();
        seedPlace("p-house", "kr-11-jongno", "HANOK", 37.5826, 126.9831, true);
        var candidate = store.eligibility(List.of("p-house", "p-missing")).items();
        assertThat(candidate.getFirst().regionCodes()).containsExactly("stamp_bukchon");
        assertThat(candidate.getLast().reason()).isEqualTo("NOT_FOUND");
        new StampService(new JdbcCheckInPlaceLookup(dataSource, tx), new JdbcStampStore(dataSource, tx),
                Clock.fixed(NOW, ZoneOffset.UTC)).checkIn(memberId, new CheckInCommand("p-house", 37.5826, 126.9831, 18));
        assertThat(store.progress(memberId, NOW).visitDays()).isOne();
    }

    @Test
    void concurrentClaimsAreUniqueAndReplayingDoesNotReequip() throws Exception {
        var store = new JdbcStampRewards(new JdbcTransactionRunner(dataSource));
        var claim = StampRewards.Change.claim("smile_profile", true);
        assertThatThrownBy(() -> store.change(memberId, claim, NOW)).hasMessage("REWARD_LOCKED");
        try (var c = dataSource.getConnection(); var p = c.prepareStatement("""
                SELECT onmaru.stamp_credit_day(?, 'CHECK_IN', i::text, now()-i*interval '1 day')
                FROM generate_series(1,30) i
                """)) {
            p.setObject(1, memberId);
            p.execute();
        }
        try (var workers = Executors.newFixedThreadPool(6)) {
            var futures = java.util.stream.IntStream.range(0, 20)
                    .mapToObj(i -> workers.submit(() -> store.change(memberId, claim, NOW))).toList();
            int created = 0;
            for (var future : futures) if (future.get(15, TimeUnit.SECONDS).created()) created++;
            assertThat(created).isOne();
        }
        assertThat(store.progress(memberId, NOW).gift("smile_profile").equipped()).isTrue();
        store.change(memberId, StampRewards.Change.select("PROFILE", null), NOW);
        assertThat(store.change(memberId, claim, NOW).progress().gift("smile_profile").equipped()).isFalse();
        assertThatThrownBy(() -> store.change(memberId, StampRewards.Change.select("COVER","smile_profile"), NOW))
                .hasMessage("SLOT_MISMATCH");
        assertThatThrownBy(() -> store.change(memberId, StampRewards.Change.select("COVER","hanok_cover"), NOW))
                .hasMessage("NOT_CLAIMED");
    }

    @Test
    void verifiesActiveHanokWithPostgisAndPersistsOneCheckInAndAward() throws Exception {
        seedPlace("p-bukchon-house", "kr-11-jongno", "HANOK", 37.5826, 126.9831, true);
        var transactions = new JdbcTransactionRunner(dataSource);
        var service = new StampService(
                new JdbcCheckInPlaceLookup(dataSource, transactions),
                new JdbcStampStore(dataSource, transactions),
                Clock.fixed(NOW, ZoneOffset.UTC));

        var first = service.checkIn(memberId,
                new CheckInCommand("p-bukchon-house", 37.5826, 126.9831, 18.4));
        var repeated = service.checkIn(memberId,
                new CheckInCommand("p-bukchon-house", 37.5826, 126.9831, 18.4));

        assertThat(first.checkIn().distanceMeters()).isZero();
        assertThat(first.newAwards()).extracting("code").containsExactly("stamp_bukchon");
        assertThat(repeated.checkIn().id()).isEqualTo(first.checkIn().id());
        assertThat(repeated.checkIn().alreadyCheckedIn()).isTrue();
        assertThat(repeated.newAwards()).isEmpty();
        assertThat(service.book(memberId).summary().collectedCount()).isEqualTo(1);
        assertThat(count("onmaru.stamp_check_ins")).isEqualTo(1);
        assertThat(count("onmaru.stamp_activity_days")).isEqualTo(1);
        assertThat(count("onmaru.stamp_awards")).isEqualTo(1);
        assertThat(rawCoordinateColumns()).isZero();
    }

    @Test
    void rejectsFarOrIneligibleCatalogPlacesWithoutWritingHistory() throws Exception {
        seedPlace("p-far-hanok", "kr-11-jongno", "HANOK", 37.5826, 126.9831, true);
        seedPlace("p-general-place", "kr-11-jongno", "HISTORIC_SITE", 37.5826, 126.9831, true);
        seedPlace("p-hidden-hanok", "kr-11-jongno", "HANOK", 37.5826, 126.9831, false);
        seedPlace("p-no-location", "kr-11-jongno", "HANOK", 37.5826, 126.9831, true);
        clearPlaceLocation("p-no-location");
        var transactions = new JdbcTransactionRunner(dataSource);
        var service = new StampService(
                new JdbcCheckInPlaceLookup(dataSource, transactions),
                new JdbcStampStore(dataSource, transactions),
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.checkIn(memberId,
                new CheckInCommand("p-far-hanok", 35.0, 127.0, 10)))
                .isInstanceOf(OutsideCheckInRadiusException.class);
        assertThatThrownBy(() -> service.checkIn(memberId,
                new CheckInCommand("p-general-place", 37.5826, 126.9831, 10)))
                .isInstanceOf(CheckInPlaceNotFoundException.class);
        assertThatThrownBy(() -> service.checkIn(memberId,
                new CheckInCommand("p-hidden-hanok", 37.5826, 126.9831, 10)))
                .isInstanceOf(CheckInPlaceNotFoundException.class);
        assertThatThrownBy(() -> service.checkIn(memberId,
                new CheckInCommand("p-no-location", 37.5826, 126.9831, 10)))
                .isInstanceOf(CheckInPlaceNotFoundException.class);
        assertThat(count("onmaru.stamp_check_ins")).isZero();
    }

    @Test
    void enforcesThirtySuccessfulCheckInsPerKoreaDayInJdbcStore() throws Exception {
        var store = new JdbcStampStore(dataSource);
        for (int index = 0; index < 31; index++) {
            var placeId = UUID.randomUUID();
            seedPlaceIdentity(placeId);
            var verified = new VerifiedPlace(placeId, "p-rate-" + index, "kr-11-jongno", 10);
            var checkedInAt = NOW.plusSeconds(index);
            if (index < 30) {
                assertThat(store.record(memberId, verified, checkedInAt, 10).checkIn())
                        .isNotNull();
            } else {
                assertThatThrownBy(() -> store.record(memberId, verified, checkedInAt, 10))
                        .isInstanceOf(CheckInRateLimitedException.class);
            }
        }
        assertThat(count("onmaru.stamp_check_ins")).isEqualTo(30);
    }

    @Test
    void serializesConcurrentMemberCheckInsAndAwardsRegionalStampOnce() throws Exception {
        var firstPlace = UUID.randomUUID();
        var secondPlace = UUID.randomUUID();
        seedPlaceIdentity(firstPlace);
        seedPlaceIdentity(secondPlace);
        var store = new JdbcStampStore(dataSource);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> {
                await(start);
                return store.record(memberId,
                        new VerifiedPlace(firstPlace, "p-concurrent-1", "kr-11-jongno", 10), NOW, 10);
            });
            var second = executor.submit(() -> {
                await(start);
                return store.record(memberId,
                        new VerifiedPlace(secondPlace, "p-concurrent-2", "kr-11-jongno", 10), NOW, 10);
            });
            start.countDown();

            var awardCount = first.get(10, TimeUnit.SECONDS).newAwards().size()
                    + second.get(10, TimeUnit.SECONDS).newAwards().size();
            assertThat(awardCount).isEqualTo(1);
            assertThat(count("onmaru.stamp_check_ins")).isEqualTo(2);
            assertThat(count("onmaru.stamp_awards")).isOne();
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void sharesTransactionWithJdbcReceiptAndRollsBackThenReplaysJavaTimeResponse() throws Exception {
        seedPlace("p-transaction-hanok", "kr-11-jongno", "HANOK", 37.5826, 126.9831, true);
        var transactions = new JdbcTransactionRunner(dataSource);
        var service = new StampService(
                new JdbcCheckInPlaceLookup(dataSource, transactions),
                new JdbcStampStore(dataSource, transactions),
                Clock.fixed(NOW, ZoneOffset.UTC));
        var receipts = new JdbcIdempotencyStore(dataSource, transactions);
        var command = new IdempotencyCommand(
                UUID.randomUUID(), memberId.toString(), "POST",
                "/api/v1/places/p-transaction-hanok/check-ins", "same-payload");
        var checkIn = new CheckInCommand("p-transaction-hanok", 37.5826, 126.9831, 18.4);

        assertThatThrownBy(() -> receipts.execute(command, Clock.fixed(NOW, ZoneOffset.UTC), () -> {
            service.checkIn(memberId, checkIn);
            throw new IllegalStateException("force rollback after stamp insert");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(count("onmaru.stamp_check_ins")).isZero();
        assertThat(count("onmaru.stamp_awards")).isZero();
        assertThat(count("onmaru.web_idempotency_receipts")).isZero();

        var created = receipts.execute(command, Clock.fixed(NOW, ZoneOffset.UTC), () -> {
            var result = service.checkIn(memberId, checkIn);
            return IdempotentResponse.created("/api/v1/check-ins/" + result.checkIn().id(), result);
        });
        var replay = new JdbcIdempotencyStore(dataSource).execute(
                command, Clock.fixed(NOW, ZoneOffset.UTC), () -> IdempotentResponse.ok("wrong"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(replay.status()).isEqualTo(201);
        assertThat(replay.body().toString()).contains("2026-09-26T02:30:00Z");
        assertThat(count("onmaru.stamp_check_ins")).isOne();
        assertThat(count("onmaru.stamp_awards")).isOne();
        assertThat(count("onmaru.web_idempotency_receipts")).isOne();
    }

    private void seedMember(UUID id) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(
                     "INSERT INTO onmaru.identity_members (id, status, created_at) VALUES (?, 'ACTIVE', ?)")) {
            statement.setObject(1, id);
            statement.setObject(2, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
            statement.executeUpdate();
        }
    }

    private void seedPlace(
            String publicId, String regionCode, String category, double latitude, double longitude, boolean active)
            throws Exception {
        var placeId = UUID.randomUUID();
        var regionId = UUID.randomUUID();
        var revisionId = UUID.randomUUID();
        var sourceId = UUID.randomUUID();
        var now = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var identity = connection.prepareStatement(
                    "INSERT INTO onmaru.catalog_place_identity (id, created_at) VALUES (?, ?)");
                 var mapping = connection.prepareStatement(
                         "INSERT INTO onmaru.catalog_place_public_ids (public_id, place_id, created_at) VALUES (?, ?, ?)");
                 var region = connection.prepareStatement(
                         "INSERT INTO onmaru.catalog_regions (id, code, name, level, active) VALUES (?, ?, ?, 'SIGUNGU', true)");
                 var revision = connection.prepareStatement(
                         "INSERT INTO onmaru.catalog_dataset_revisions (id, dataset, status, fetched_at, published_at) VALUES (?, ?, 'PUBLISHED', ?, ?)");
                 var activeRevision = connection.prepareStatement(
                         "INSERT INTO onmaru.catalog_active_datasets (dataset, revision_id, activated_at) VALUES (?, ?, ?)");
                 var source = connection.prepareStatement("""
                         INSERT INTO onmaru.catalog_place_sources
                             (id, place_id, provider, dataset, external_id, language, fetched_at)
                         VALUES (?, ?, 'TEST', ?, ?, 'ko', ?)
                         """);
                 var version = connection.prepareStatement("""
                         INSERT INTO onmaru.catalog_place_versions
                             (revision_id, place_id, source_ref_id, region_id, name, category, location,
                              visit_review_eligible, status, normalized_hash)
                         VALUES (?, ?, ?, ?, ?, ?,
                                 ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography,
                                 true, ?::onmaru.catalog_place_status, ?)
                         """)) {
                var dataset = "TEST-" + publicId;
                identity.setObject(1, placeId);
                identity.setObject(2, now);
                identity.executeUpdate();
                mapping.setString(1, publicId);
                mapping.setObject(2, placeId);
                mapping.setObject(3, now);
                mapping.executeUpdate();
                region.setObject(1, regionId);
                region.setString(2, regionCode + "-" + publicId.substring(2));
                region.setString(3, regionCode);
                region.executeUpdate();
                revision.setObject(1, revisionId);
                revision.setString(2, dataset);
                revision.setObject(3, now);
                revision.setObject(4, now);
                revision.executeUpdate();
                activeRevision.setString(1, dataset);
                activeRevision.setObject(2, revisionId);
                activeRevision.setObject(3, now);
                activeRevision.executeUpdate();
                source.setObject(1, sourceId);
                source.setObject(2, placeId);
                source.setString(3, dataset);
                source.setString(4, publicId);
                source.setObject(5, now);
                source.executeUpdate();
                version.setObject(1, revisionId);
                version.setObject(2, placeId);
                version.setObject(3, sourceId);
                version.setObject(4, regionId);
                version.setString(5, publicId);
                version.setString(6, category);
                version.setDouble(7, longitude);
                version.setDouble(8, latitude);
                version.setString(9, active ? "ACTIVE" : "HIDDEN");
                version.setString(10, "hash-" + publicId);
                version.executeUpdate();
                connection.commit();
            } catch (Exception exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private void seedPlaceIdentity(UUID placeId) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(
                     "INSERT INTO onmaru.catalog_place_identity (id, created_at) VALUES (?, ?)")) {
            statement.setObject(1, placeId);
            statement.setObject(2, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
            statement.executeUpdate();
        }
    }

    private void clearPlaceLocation(String publicId) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     UPDATE onmaru.catalog_place_versions version
                     SET location = NULL
                     FROM onmaru.catalog_place_public_ids mapping
                     WHERE mapping.place_id = version.place_id AND mapping.public_id = ?
                     """)) {
            statement.setString(1, publicId);
            statement.executeUpdate();
        }
    }

    private long count(String relation) throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT count(*) FROM " + relation)) {
            result.next();
            return result.getLong(1);
        }
    }

    private long rawCoordinateColumns() throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT count(*)
                     FROM information_schema.columns
                     WHERE table_schema = 'onmaru'
                       AND table_name = 'stamp_check_ins'
                       AND column_name IN ('latitude', 'longitude')
                     """);
             var result = statement.executeQuery()) {
            result.next();
            return result.getLong(1);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static String jdbcUrl() {
        return databaseUrl;
    }
}
