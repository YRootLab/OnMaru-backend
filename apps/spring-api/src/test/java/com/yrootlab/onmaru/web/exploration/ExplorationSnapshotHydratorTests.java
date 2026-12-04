package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.catalog.application.query.detail.CoordinatesProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.ImageProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.InMemoryPlaceDetailStore;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceDetailQueryService;
import com.yrootlab.onmaru.catalog.application.query.detail.PlaceProjection;
import com.yrootlab.onmaru.catalog.application.query.detail.RegionProjection;
import com.yrootlab.onmaru.journey.exploration.ExplorationRun;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunOutcome;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.exploration.ExplorationSnapshot;
import com.yrootlab.onmaru.journey.exploration.PersistedExplorationBoard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExplorationSnapshotHydratorTests {

    private static final Instant NOW = Instant.parse("2026-11-17T00:00:00Z");

    private InMemoryPlaceDetailStore placeDetailStore;
    private ExplorationSnapshotHydrator hydrator;

    @BeforeEach
    void setUp() {
        placeDetailStore = new InMemoryPlaceDetailStore();
        hydrator = new ExplorationSnapshotHydrator(new PlaceDetailQueryService(placeDetailStore, (memberId, placeId) -> false));
    }

    @Test void groundingStaysReportedOnlyAndHiddenPlaceClaimsAreNotExposed() throws Exception {
        placeDetailStore.add(publicPlace("p-jeonju-1","전주 한옥마을","HANOK_VILLAGE"));
        placeDetailStore.add(PlaceProjection.hidden("p-hidden-3"));
        var a=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e1","p-jeonju-1","src-1","rev-1",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A);
        var hidden=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e2","p-hidden-3","src-2","rev-1",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.C);
        var visibleClaim=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c1","FACT","카탈로그 근거 문장",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.A,List.of(a));
        var hiddenClaim=new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c2","FACT","숨겨진 장소 문장",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.C,List.of(hidden));
        var grounding=new com.yrootlab.onmaru.journey.exploration.GroundingDetails(Map.of("p-jeonju-1",new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(visibleClaim)),"p-hidden-3",new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(hiddenClaim))),List.of(new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("summary-hidden","FACT","숨겨진 요약",com.yrootlab.onmaru.journey.exploration.GroundingDetails.Tier.C,List.of(hidden))),null,null,List.of());
        var board=hydrator.boardForTurnRefs(List.of("p-jeonju-1","p-hidden-3"),Map.of("p-jeonju-1","기존 이유"),grounding);
        var published=(com.yrootlab.onmaru.journey.exploration.GroundingDetails)board.get("grounding");
        assertThat(published.places()).containsOnlyKeys("p-jeonju-1");assertThat(published.summaryClaims()).isEmpty();
        assertThat(published.unverifiedConditionsStatus().name()).isEqualTo("NOT_REPORTED");assertThat(published.unverifiedConditions()).isEmpty();
        var json=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(published);
        assertThat(json).contains("STRUCTURAL_ONLY","reportedSources").doesNotContain("숨겨진 장소","p-hidden");
        var legacy=com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported();
        assertThat(legacy.places()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void turnBoardHydratesStoredRefsWithReasonsRegionResourceAndSkipsHiddenPlaces() {
        placeDetailStore.add(publicPlace("p-jeonju-1", "전주 한옥마을", "HANOK_VILLAGE"));
        placeDetailStore.add(publicPlace("p-jeonju-2", "경기전", "CULTURAL_HERITAGE"));
        placeDetailStore.add(PlaceProjection.hidden("p-hidden-3"));

        var board = hydrator.boardForTurnRefs(
                List.of("p-jeonju-1", "p-hidden-3", "p-jeonju-2"),
                Map.of("p-jeonju-1", "고요한 골목 산책 코스"));

        assertThat(board).isNotNull();
        var candidates = (List<Map<String, Object>>) board.get("candidates");
        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0)).containsEntry("reason", "고요한 골목 산책 코스");
        assertThat(candidates.get(1).get("reason")).isNull();
        var resources = (List<Map<String, Object>>) board.get("resources");
        assertThat(resources).anySatisfy(resource -> assertThat(resource).containsEntry("title", "전주 한옥마을"));
        assertThat(resources).anySatisfy(resource -> assertThat(resource)
                .containsEntry("title", "전북 전주"));
    }

    @Test
    void turnBoardIsNullWhenNoStoredRefResolvesToPublicPlace() {
        placeDetailStore.add(PlaceProjection.hidden("p-hidden-only"));
        assertThat(hydrator.boardForTurnRefs(List.of("p-hidden-only"), Map.of())).isNull();
        assertThat(hydrator.boardForTurnRefs(List.of(), Map.of())).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void storedBoardsAndTranscriptRefsKeepOneThroughFivePlacesAndCapAtFive() {
        var refs = java.util.stream.IntStream.rangeClosed(1, 6).mapToObj(i -> "p-906-" + i).toList();
        refs.forEach(id -> placeDetailStore.add(publicPlace(id, id, "HANOK_VILLAGE")));
        for (int count = 1; count <= 6; count++) {
            var storedRefs = refs.subList(0, count);
            var persisted = new PersistedExplorationBoard("LLM", null, "PROPOSAL", storedRefs, Map.of(), "요약");
            var board = (Map<String, Object>) hydrator.hydrate(completedSnapshot(ExplorationRunOutcome.PROPOSAL, persisted)).board();
            var expected = storedRefs.subList(0, Math.min(count, 5));
            for (var hydrated : List.of(board, hydrator.boardForTurnRefs(storedRefs, Map.of()))) {
                var candidates = (List<Map<String, Object>>) hydrated.get("candidates");
                assertThat(candidates).extracting(item -> (String) ((Map<?, ?>) item.get("placeRef")).get("id"))
                        .containsExactlyElementsOf(expected);
            }
        }
    }

    @Test
    void allUnavailableProposalKeepsOutcomeAndNullBoardWithoutEmptySuccessfulBoard() {
        placeDetailStore.add(PlaceProjection.hidden("p-hidden-only"));
        var persisted = new PersistedExplorationBoard("LLM", null, "PROPOSAL", List.of("p-hidden-only"), Map.of(), "요약");
        var snapshot = completedSnapshot(ExplorationRunOutcome.PROPOSAL, persisted);
        var response = ExplorationResponse.from(snapshot, hydrator.hydrate(snapshot));
        assertThat(response.board()).isNull();
        assertThat(response.latestRun().outcome()).isEqualTo("PROPOSAL");
        assertThat(hydrator.hydrate(snapshot).unavailableRefs()).containsExactly(Map.of("type", "PLACE", "id", "p-hidden-only"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void hydratesMultiPlaceLlmProposalBoardWithReasonsSummaryAndUnavailableRefs() {
        placeDetailStore.add(publicPlace("p-jeonju-1", "전주 한옥마을", "HANOK_VILLAGE"));
        placeDetailStore.add(publicPlace("p-jeonju-2", "경기전", "CULTURAL_HERITAGE"));
        placeDetailStore.add(PlaceProjection.hidden("p-hidden-3"));

        var board = new PersistedExplorationBoard(
                "LLM",
                null,
                "PROPOSAL",
                List.of("p-jeonju-1", "p-jeonju-2", "p-hidden-3", "p-jeonju-1"),
                Map.of(
                        "p-jeonju-1", "전통 한옥이 잘 보존된 대표 산책 코스입니다.",
                        "p-jeonju-2", "태조 어진을 모신 역사 공간입니다."),
                "전주 한옥과 역사를 함께 둘러보는 당일치기 일정입니다.");
        var snapshot = completedSnapshot(ExplorationRunOutcome.PROPOSAL, board);

        var hydrated = hydrator.hydrate(snapshot);

        assertThat(hydrated.execution())
                .containsEntry("dataMode", "PUBLIC")
                .containsEntry("engine", "LLM")
                .containsEntry("rankingVersion", "ai-rag-v1")
                .containsEntry("datasetRevision", "catalog-current");
        assertThat(hydrated.unavailableRefs())
                .containsExactly(Map.of("type", "PLACE", "id", "p-hidden-3"));

        Map<String, Object> responseBoard = (Map<String, Object>) hydrated.board();
        assertThat(responseBoard).containsEntry("querySummary", "전주 한옥과 역사를 함께 둘러보는 당일치기 일정입니다.");
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) responseBoard.get("candidates");
        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0)).containsEntry("placeRef", Map.of("type", "PLACE", "id", "p-jeonju-1"))
                .containsEntry("reason", "전통 한옥이 잘 보존된 대표 산책 코스입니다.");
        assertThat(candidates.get(1)).containsEntry("placeRef", Map.of("type", "PLACE", "id", "p-jeonju-2"))
                .containsEntry("reason", "태조 어진을 모신 역사 공간입니다.");
    }

    @Test
    void handlesNoResultsAndRunningStatusWithoutExposingBoardOrStaleDegradedReason() {
        var noResultBoard = new PersistedExplorationBoard("LLM", null, "NO_RESULTS", List.of(), Map.of(), null);
        var noResultsHydrated = hydrator.hydrate(completedSnapshot(ExplorationRunOutcome.NO_RESULTS, noResultBoard));

        assertThat(noResultsHydrated.board()).isNull();
        assertThat(noResultsHydrated.unavailableRefs()).isEmpty();
        assertThat(noResultsHydrated.execution()).containsEntry("engine", "LLM")
                .containsEntry("rankingVersion", "ai-rag-v1");

        var runningSnapshot = new ExplorationSnapshot(
                UUID.randomUUID(),
                1,
                "kr-45-jeonju",
                new ExplorationRun(
                        UUID.randomUUID(),
                        ExplorationRunStatus.RUNNING,
                        "LLM",
                        "RETRIEVING",
                        null,
                        null,
                        NOW,
                        NOW,
                        NOW.plusSeconds(30)),
                NOW,
                new PersistedExplorationBoard("BASELINE", "AI_TIMEOUT", "INITIAL_BOARD", List.of("p-old"), Map.of(), null));

        var response = ExplorationResponse.from(runningSnapshot, hydrator.hydrate(runningSnapshot));
        assertThat(response.board()).isNull();
        assertThat(response.latestRun().engine()).isEqualTo("LLM");
        assertThat(response.latestRun().degradedReason()).isNull();
    }

    @Test
    void mapsQuotaExceededBaselineWithRetryAfterAndExplicitQuotaFailure() {
        placeDetailStore.add(publicPlace("p-jeonju-1", "전주 한옥마을", "HANOK_VILLAGE"));
        var baselineBoard = new PersistedExplorationBoard(
                "BASELINE", "AI_QUOTA_EXCEEDED", "INITIAL_BOARD", List.of("p-jeonju-1"), Map.of(), null);
        var baselineSnapshot = new ExplorationSnapshot(
                UUID.randomUUID(),
                1,
                "kr-45-jeonju",
                new ExplorationRun(
                        UUID.randomUUID(),
                        ExplorationRunStatus.COMPLETED,
                        "BASELINE",
                        null,
                        ExplorationRunOutcome.INITIAL_BOARD,
                        null,
                        NOW,
                        NOW,
                        NOW.plusSeconds(30),
                        "AI_QUOTA_EXCEEDED",
                        12_000L,
                        null),
                NOW,
                baselineBoard);

        var baselineResponse = ExplorationResponse.from(baselineSnapshot, hydrator.hydrate(baselineSnapshot));
        assertThat(baselineResponse.board()).isNotNull();
        assertThat(baselineResponse.execution()).containsEntry("engine", "BASELINE");
        assertThat(baselineResponse.latestRun().status()).isEqualTo("COMPLETED");
        assertThat(baselineResponse.latestRun().engine()).isEqualTo("BASELINE");
        assertThat(baselineResponse.latestRun().degradedReason()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(baselineResponse.latestRun().retryAfterMs()).isEqualTo(12_000);
        assertThat(baselineResponse.latestRun().error()).isNull();

        UUID failedRunId = UUID.randomUUID();
        var failedSnapshot = new ExplorationSnapshot(
                UUID.randomUUID(),
                0,
                "kr-45-jeonju",
                new ExplorationRun(
                        failedRunId,
                        ExplorationRunStatus.FAILED,
                        "BASELINE",
                        null,
                        null,
                        null,
                        NOW,
                        NOW,
                        NOW.plusSeconds(30),
                        "AI_QUOTA_EXCEEDED",
                        15_000L,
                        "AI_QUOTA_EXCEEDED"),
                NOW,
                null);

        var failedResponse = ExplorationResponse.from(failedSnapshot, hydrator.hydrate(failedSnapshot));
        assertThat(failedResponse.board()).isNull();
        assertThat(failedResponse.latestRun().status()).isEqualTo("FAILED");
        assertThat(failedResponse.latestRun().outcome()).isNull();
        assertThat(failedResponse.latestRun().degradedReason()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(failedResponse.latestRun().retryAfterMs()).isEqualTo(15_000);
        assertThat(failedResponse.latestRun().error())
                .isEqualTo(Map.of("code", "AI_QUOTA_EXCEEDED", "requestId", "run-" + failedRunId));
    }

    private ExplorationSnapshot completedSnapshot(ExplorationRunOutcome outcome, PersistedExplorationBoard board) {
        return new ExplorationSnapshot(
                UUID.randomUUID(),
                1,
                "kr-45-jeonju",
                new ExplorationRun(
                        UUID.randomUUID(),
                        ExplorationRunStatus.COMPLETED,
                        board.engine(),
                        null,
                        outcome,
                        null,
                        NOW,
                        NOW,
                        NOW.plusSeconds(30)),
                NOW,
                board);
    }

    private static PlaceProjection publicPlace(String id, String name, String category) {
        return PlaceProjection.publicPlace(
                id,
                name,
                category,
                new RegionProjection("kr-45-jeonju", "전북 전주"),
                "전북특별자치도 전주시 완산구",
                new CoordinatesProjection(35.815, 127.153),
                List.of(new ImageProjection("https://cdn.onmaru.site/" + id + ".jpg", name)),
                name + " 설명",
                List.of(),
                null);
    }
}
