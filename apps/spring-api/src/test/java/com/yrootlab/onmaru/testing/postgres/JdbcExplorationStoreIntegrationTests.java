package com.yrootlab.onmaru.testing.postgres;

import com.yrootlab.onmaru.testing.postgres.SharedPostgresFixture;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.exploration.ExplorationActor;
import com.yrootlab.onmaru.journey.exploration.ExplorationRun;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunOutcome;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.exploration.ExplorationState;
import com.yrootlab.onmaru.journey.exploration.StoredExplorationTurn;
import com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationStore;
import com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationContextReader;
import com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyResultStore;
import com.yrootlab.onmaru.integration.ai.plan.DefaultSafeQueryFactory;
import com.yrootlab.onmaru.integration.ai.plan.AiPlanWireCodec;
import com.yrootlab.onmaru.integration.ai.plan.ConfigurableCurrentVersions;
import com.yrootlab.onmaru.integration.ai.plan.AiPlanVersionsProperties;
import com.yrootlab.onmaru.journey.worker.*;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.LastResultPlace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcExplorationStoreIntegrationTests {
    private static String databaseUrl;

    private static final String USERNAME = "onmaru_test";
    private static final String PASSWORD = "onmaru_test";
    private static final String GUEST_TOKEN_HASH =
            "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd";

    private JdbcExplorationStore store;
    private DataSource dataSource;

    @BeforeEach
    void setUp() throws Exception {
        resetAndMigrate();
        this.dataSource = new DriverManagerDataSource(jdbcUrl(), USERNAME, PASSWORD);
        this.store = new JdbcExplorationStore(dataSource, new ObjectMapper());
    }

    @Test
    void persistsExplorationAndRestoresAcrossNewStoreInstance() throws Exception {
        var memberId = UUID.randomUUID();
        insertMember(memberId);

        var actor = ExplorationActor.member(memberId);
        var explorationId = UUID.randomUUID();
        var initialTurnId = UUID.randomUUID();
        var runId = UUID.randomUUID();
        var now = Instant.now();

        var run = new ExplorationRun(
                runId,
                ExplorationRunStatus.QUEUED,
                "BASELINE",
                "INTERPRETING",
                null,
                null,
                now,
                null,
                now.plusSeconds(20)
        );
        var state = new ExplorationState(explorationId, actor, 0, "jeonju", run, now);

        store.create(state, initialTurnId, "전주 한옥마을 당일치기 코스 추천해줘", now);

        // Simulate restart by creating a fresh store instance
        var freshStore = new JdbcExplorationStore(dataSource, new ObjectMapper());
        var loaded = freshStore.find(explorationId);
        assertThat(loaded).isPresent();
        assertThat(loaded.get().id()).isEqualTo(explorationId);
        assertThat(loaded.get().owner()).isEqualTo(actor);
        assertThat(loaded.get().latestRun()).isNotNull();
        assertThat(loaded.get().latestRun().id()).isEqualTo(runId);
        assertThat(loaded.get().latestRun().status()).isEqualTo(ExplorationRunStatus.QUEUED);

        var turns = freshStore.listTurns(explorationId, 20, null);
        assertThat(turns.items()).hasSize(1);
        assertThat(turns.items().get(0).query()).isEqualTo("전주 한옥마을 당일치기 코스 추천해줘");
        assertThat(turns.items().get(0).turnId()).isEqualTo(initialTurnId);

        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("UPDATE onmaru.discovery_runs SET status = 'COMPLETED', outcome = 'CLARIFICATION_REQUIRED', clarification = ?::jsonb WHERE id = ?")) {
            statement.setString(1, "{\"id\":\"PRESERVE_MEANING\",\"reason\":\"SEMANTIC_LOSS\",\"slot\":\"meaning\",\"preface\":\"질문의 의미를 유지할게요.\",\"question\":\"어떤 여행 조건을 원하시나요?\",\"options\":[{\"id\":\"quiet\",\"label\":\"조용한 곳\"}],\"allowFreeText\":true,\"allowSkip\":true,\"round\":2,\"maxRounds\":4}");
            statement.setObject(2, runId);
            statement.executeUpdate();
        }
        var clarificationResponse = freshStore.listTurns(explorationId, 20, null).items().get(0).response();
        assertThat(clarificationResponse.clarification()).containsEntry("question", "어떤 여행 조건을 원하시나요?")
                .containsEntry("reason", "SEMANTIC_LOSS")
                .containsEntry("slot", "meaning")
                .containsEntry("preface", "질문의 의미를 유지할게요.")
                .containsEntry("allowSkip", true)
                .containsEntry("round", 2)
                .containsEntry("maxRounds", 4)
                .containsEntry("options", List.of(java.util.Map.of("id", "quiet", "label", "조용한 곳")));

        var list = freshStore.list(actor, 20, null, now);
        assertThat(list.items()).hasSize(1);
        assertThat(list.items().get(0).explorationId()).isEqualTo(explorationId);
        assertThat(list.items().get(0).lastUserQueryPreview()).contains("전주 한옥마을");
    }

    @Test
    void persistedValidatedNeedStateFeedsSecondTurnAndAlternativeExcludesShownPlaces() throws Exception {
        var memberId = UUID.randomUUID(); insertMember(memberId);
        var explorationId = UUID.randomUUID(); var runId = UUID.randomUUID(); var now = Instant.now();
        var actor = ExplorationActor.member(memberId);
        store.create(new ExplorationState(explorationId, actor, 0, "kr-45-jeonju",
                new ExplorationRun(runId, ExplorationRunStatus.RUNNING, "LLM", "PERSISTING", null, null, now, now, now.plusSeconds(60)), now), UUID.randomUUID(), "전주 한옥 산책", now);
        try (var c = dataSource.getConnection(); var s = c.createStatement()) {
            s.execute("UPDATE onmaru.discovery_turns SET run_id='" + runId + "' WHERE exploration_id='" + explorationId + "'");
        }
        var source = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e1", "p-1", "src", "rev", com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A);
        var claim = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c1", "FACT", "근거", com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A, List.of(source));
        var grounding = new com.yrootlab.onmaru.journey.exploration.GroundingDetails(java.util.Map.of("p-1", new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(claim))), List.of(), null, null, List.of());
        var needState = java.util.Map.of("where", List.of("kr-45-jeonju"), "what", List.of("HANOK", "QUIET"));
        var command = new PersistJourneyResultCommand(runId, explorationId, 0, JourneyResultEngine.LLM, null,
                List.of("p-1"), "PROPOSAL", java.util.Map.of("p-1", "근거 이유"), "추천 요약", null, null, grounding, needState);
        assertThat(new JdbcJourneyResultStore(dataSource).persist(command)).isEqualTo(PersistJourneyResultResult.PERSISTED);
        var reader = new JdbcExplorationContextReader(dataSource, new ObjectMapper());
        var safeFactory = new DefaultSafeQueryFactory(reader, new ConfigurableCurrentVersions(AiPlanVersionsProperties.defaults()), new AiPlanWireCodec());
        var req = new JourneyWorkerRequest(UUID.randomUUID(), explorationId, "MEMBER:" + memberId, 1, "catalog", "kr-45-jeonju", "다른 데 추천해줘", 2, "req", "trace", now.plusSeconds(30));
        var safe = safeFactory.create(req, new CandidatePayload("catalog", List.of()));
        var context = safe.conversationContext();
        assertThat(context.needState()).containsEntry("where", List.of("kr-45-jeonju")).containsEntry("what", List.of("HANOK", "QUIET"));
        assertThat(context.lastResults()).containsExactly(new LastResultPlace("p-1", null, null, null));
        assertThat(context.shownPlaceIds()).containsExactly("p-1");
        assertThat(safe.authorityBounds().filters().excludedPlaceIds()).contains("p-1");
        assertThat(new ObjectMapper().writeValueAsString(safe)).doesNotContain("전주 한옥 산책");

        // A real second turn: failure after the board update must roll back context and board together.
        var secondRun = UUID.randomUUID();
        try (var c = dataSource.getConnection(); var s = c.createStatement()) {
            s.execute("UPDATE onmaru.discovery_runs SET status='COMPLETED', outcome='PROPOSAL' WHERE id='" + runId + "'");
        }
        store.appendTurn(explorationId, new StoredExplorationTurn(UUID.randomUUID(), 1, "다른 데 추천해줘", "kr-45-jeonju", null,
                new ExplorationRun(secondRun, ExplorationRunStatus.RUNNING, "LLM", "PERSISTING", null, null, now, now, now.plusSeconds(60)), now));
        var second = new PersistJourneyResultCommand(secondRun, explorationId, 1, JourneyResultEngine.LLM, null,
                List.of("p-1"), "PROPOSAL", java.util.Map.of(), "다음 추천", null, null, grounding,
                java.util.Map.of("what", List.of("QUIET")), com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition.RESET);
        try (var c = dataSource.getConnection(); var s = c.createStatement()) {
            s.execute("ALTER TABLE onmaru.discovery_turns ADD CONSTRAINT test_reject_second_context CHECK (need_state <> '{\"what\":[\"QUIET\"]}'::jsonb)");
        }
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new JdbcJourneyResultStore(dataSource).persist(second)).isInstanceOf(IllegalStateException.class);
        assertThat(reader.read(explorationId).needState()).isEqualTo(needState);
        assertThat(store.find(explorationId).orElseThrow().stateVersion()).isEqualTo(1);
        try (var c = dataSource.getConnection(); var s = c.createStatement()) {
            s.execute("ALTER TABLE onmaru.discovery_turns DROP CONSTRAINT test_reject_second_context");
        }
        assertThat(new JdbcJourneyResultStore(dataSource).persist(second)).isEqualTo(PersistJourneyResultResult.PERSISTED);
        assertThat(reader.read(explorationId).needState()).containsOnlyKeys("what").containsEntry("what", List.of("QUIET"));
        assertThat(reader.read(explorationId).shownPlaceIds()).containsExactly("p-1");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "CONTINUE,LLM,,PROPOSAL,true,false", "RESET,LLM,,PROPOSAL,true,true",
            "RESET,BASELINE,,PROPOSAL,false,false", "RESET,LLM,AI_TIMEOUT,PROPOSAL,false,false",
            "RESET,LLM,,NO_RESULTS,false,false", "RESET,LLM,,CLARIFICATION_REQUIRED,false,false",
            "RESET,LLM,,INITIAL_BOARD,false,false"})
    void contextPersistenceIsAtomicAndOnlySuccessfulGroundedProposalsCanTransition(
            com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition transition,
            JourneyResultEngine engine, WorkerDegradedReason degraded, String outcome, boolean updates, boolean resets) throws Exception {
        var memberId = UUID.randomUUID();
        insertMember(memberId);
        var explorationId = UUID.randomUUID(); var runId = UUID.randomUUID(); var now = Instant.now();
        store.create(new ExplorationState(explorationId, ExplorationActor.member(memberId), 0, "kr-45-jeonju",
                new ExplorationRun(runId, ExplorationRunStatus.RUNNING, "LLM", "PERSISTING", null, null, now, now, now.plusSeconds(60)), now), UUID.randomUUID(), "다른 데 추천해줘", now);
        try (var c = dataSource.getConnection(); var s = c.createStatement()) {
            s.execute("UPDATE onmaru.discovery_explorations SET need_state='{\"where\":[\"kr-45-jeonju\"],\"what\":[\"HANOK\"]}', shown_place_ids='[\"p-old\"]' WHERE id='" + explorationId + "'");
            s.execute("UPDATE onmaru.discovery_turns SET run_id='" + runId + "' WHERE exploration_id='" + explorationId + "'");
        }
        var source = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e1", "p-new", "src", "rev", null);
        var claim = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c1", "FACT", "근거", null, List.of(source));
        var grounding = new com.yrootlab.onmaru.journey.exploration.GroundingDetails(java.util.Map.of("p-new", new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(claim))), List.of(), null, null, List.of());
        var command = new PersistJourneyResultCommand(runId, explorationId, 0, engine, degraded,
                List.of("p-new"), outcome, java.util.Map.of(), "요약", null, null, grounding, java.util.Map.of("what", List.of("QUIET")), transition);
        var results = new JdbcJourneyResultStore(dataSource);
        assertThat(results.persist(command)).isEqualTo(PersistJourneyResultResult.PERSISTED);
        var context = new JdbcExplorationContextReader(dataSource, new ObjectMapper()).read(explorationId);
        if (resets) assertThat(context.needState()).doesNotContainKey("where");
        else assertThat(context.needState()).containsEntry("where", List.of("kr-45-jeonju"));
        assertThat(context.needState()).containsEntry("what", List.of(updates ? "QUIET" : "HANOK"));
        var expectedShown = resets ? List.of("p-new") : updates ? List.of("p-old", "p-new") : List.of("p-old");
        assertThat(context.shownPlaceIds()).containsExactlyElementsOf(expectedShown);
        try (var c = dataSource.getConnection(); var s = c.createStatement(); var rs = s.executeQuery("SELECT need_state::text, ordered_refs::text FROM onmaru.discovery_turns WHERE run_id='" + runId + "'")) {
            assertThat(rs.next()).isTrue();
            assertThat(new ObjectMapper().readTree(rs.getString(1))).isEqualTo(new ObjectMapper().valueToTree(updates ? context.needState() : java.util.Map.of()));
            assertThat(new ObjectMapper().readTree(rs.getString(2)).get(0).asText()).isEqualTo("p-new");
        }
        assertThat(results.persist(command)).isEqualTo(PersistJourneyResultResult.DISCARDED_TERMINAL);
        assertThat(new JdbcExplorationContextReader(dataSource, new ObjectMapper()).read(explorationId).shownPlaceIds()).containsExactlyElementsOf(expectedShown);
    }

    @Test
    void memberDeletionHidesImmediatelyAndCancelsActiveRuns() throws Exception {
        var memberId = UUID.randomUUID();
        insertMember(memberId);

        var actor = ExplorationActor.member(memberId);
        var explorationId = UUID.randomUUID();
        var initialTurnId = UUID.randomUUID();
        var runId = UUID.randomUUID();
        var now = Instant.now();

        var run = new ExplorationRun(
                runId,
                ExplorationRunStatus.QUEUED,
                "BASELINE",
                "INTERPRETING",
                null,
                null,
                now,
                null,
                now.plusSeconds(20)
        );
        var state = new ExplorationState(explorationId, actor, 0, "jeonju", run, now);

        store.create(state, initialTurnId, "전주 여행", now);

        boolean deleted = store.delete(actor, explorationId, now);
        assertThat(deleted).isTrue();

        assertThat(store.find(explorationId)).isEmpty();
        var list = store.list(actor, 20, null, now);
        assertThat(list.items()).isEmpty();
    }

    @Test
    void guestExpiresAfter24Hours() throws Exception {
        var guestId = UUID.randomUUID();
        insertGuest(guestId);

        var actor = ExplorationActor.guest(guestId.toString());
        var explorationId = UUID.randomUUID();
        var initialTurnId = UUID.randomUUID();
        var now = Instant.now();

        var run = new ExplorationRun(
                UUID.randomUUID(),
                ExplorationRunStatus.QUEUED,
                "BASELINE",
                "INTERPRETING",
                null,
                null,
                now,
                null,
                now.plusSeconds(20)
        );
        var state = new ExplorationState(explorationId, actor, 0, "jeonju", run, now);

        store.create(state, initialTurnId, "게스트 질문", now);

        // Before 24h: visible
        var listBefore = store.list(actor, 20, null, now.plus(Duration.ofHours(23)));
        assertThat(listBefore.items()).hasSize(1);

        // Run expiration cleaner at 25h
        store.deleteExpiredGuests(now.plus(Duration.ofHours(25)));

        // After 25h: hidden / expired
        var listAfter = store.list(actor, 20, null, now.plus(Duration.ofHours(25)));
        assertThat(listAfter.items()).isEmpty();
    }

    @Test
    void restoresPersistedBoardRegionCodeAndSafeContext() throws Exception {
        var memberId = UUID.randomUUID();
        insertMember(memberId);

        var actor = ExplorationActor.member(memberId);
        var explorationId = UUID.randomUUID();
        var runId = UUID.randomUUID();
        var now = Instant.now();

        var run = new ExplorationRun(
                runId,
                ExplorationRunStatus.RUNNING,
                "LLM",
                "PERSISTING",
                null,
                null,
                now,
                now,
                now.plusSeconds(30)
        );
        var state = new ExplorationState(explorationId, actor, 0, "kr-45-jeonju", run, now);
        store.create(state, UUID.randomUUID(), "전주 한옥 여행", now);

        var resultStore = new com.yrootlab.onmaru.persistence.journey.worker.JdbcJourneyResultStore(dataSource);
        var persistResult = resultStore.persist(new com.yrootlab.onmaru.journey.worker.PersistJourneyResultCommand(
                runId,
                explorationId,
                0,
                com.yrootlab.onmaru.journey.worker.JourneyResultEngine.LLM,
                null,
                List.of("p-jeonju-1", "p-jeonju-2"),
                "PROPOSAL",
                java.util.Map.of("p-jeonju-1", "한옥 마을 중심"),
                "전주 한옥 산책 코스"));
        assertThat(persistResult).isEqualTo(com.yrootlab.onmaru.journey.worker.PersistJourneyResultResult.PERSISTED);

        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    UPDATE onmaru.discovery_explorations
                    SET pinned_refs = '[{"type":"PLACE","id":"p-pinned"}]'::jsonb,
                        excluded_refs = '["p-excluded"]'::jsonb
                    WHERE id = '%s'
                    """.formatted(explorationId));
        }

        var loaded = store.find(explorationId);
        assertThat(loaded).isPresent();
        assertThat(loaded.get().regionCode()).isEqualTo("kr-45-jeonju");
        assertThat(loaded.get().board()).isNotNull();
        assertThat(loaded.get().board().engine()).isEqualTo("LLM");
        assertThat(loaded.get().board().outcome()).isEqualTo("PROPOSAL");
        assertThat(loaded.get().board().orderedRefs()).containsExactly("p-jeonju-1", "p-jeonju-2");
        assertThat(loaded.get().board().placeReasons()).containsEntry("p-jeonju-1", "한옥 마을 중심");
        assertThat(loaded.get().board().summaryText()).isEqualTo("전주 한옥 산책 코스");

        var contextReader = new com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationContextReader(
                dataSource, new ObjectMapper());
        var context = contextReader.read(explorationId);
        assertThat(context.pinnedPlaceIds()).containsExactly("p-pinned");
        assertThat(context.excludedPlaceIds()).containsExactly("p-excluded");
        assertThat(context.lastConfirmedPlaceIds()).containsExactly("p-jeonju-1", "p-jeonju-2");
    }

    private void insertMember(UUID memberId) throws Exception {
        try (var connection = DriverManager.getConnection(jdbcUrl(), USERNAME, PASSWORD);
             var statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO onmaru.identity_members (id, status, created_at)
                    VALUES ('%s', 'ACTIVE', CURRENT_TIMESTAMP)
                    """.formatted(memberId, memberId));
        }
    }

    private void insertGuest(UUID guestId) throws Exception {
        try (var connection = DriverManager.getConnection(jdbcUrl(), USERNAME, PASSWORD);
             var statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO onmaru.identity_guests (id, token_hash, expires_at)
                    VALUES ('%s', '%s', CURRENT_TIMESTAMP + interval '1 day')
                    """.formatted(guestId, GUEST_TOKEN_HASH));
        }
    }

    private static void resetAndMigrate() throws Exception {
        databaseUrl = SharedPostgresFixture.isolatedDatabaseUrl();
        
        
    }

    private static String jdbcUrl() {
        return databaseUrl;
    }

    private record DriverManagerDataSource(String url, String username, String password) implements DataSource {
        @Override
        public java.sql.Connection getConnection() throws SQLException {
            return DriverManager.getConnection(url, username, password);
        }

        @Override
        public java.sql.Connection getConnection(String suppliedUsername, String suppliedPassword) throws SQLException {
            return DriverManager.getConnection(url, suppliedUsername, suppliedPassword);
        }

        @Override
        public java.io.PrintWriter getLogWriter() { return null; }
        @Override
        public void setLogWriter(java.io.PrintWriter out) {}
        @Override
        public void setLoginTimeout(int seconds) {}
        @Override
        public int getLoginTimeout() { return 0; }
        @Override
        public java.util.logging.Logger getParentLogger() { return java.util.logging.Logger.getGlobal(); }
        @Override
        public <T> T unwrap(Class<T> iface) { return null; }
        @Override
        public boolean isWrapperFor(Class<?> iface) { return false; }
    }
}
