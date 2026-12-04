package com.yrootlab.onmaru.journey.exploration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExplorationServiceTests {

    private static final Instant NOW = Instant.parse("2026-09-16T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryExplorationStore store;
    private RecordingRunDispatcher dispatcher;
    private ExplorationService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryExplorationStore();
        dispatcher = new RecordingRunDispatcher();
        service = new ExplorationService(store, dispatcher, CLOCK);
    }

    @Test
    void missingRegionCompletesWithClarificationWithoutDispatchingAi() {
        var result = service.create(
                ExplorationActor.guest("guest-a"),
                new CreateExplorationCommand("조용한 한옥 여행을 하고 싶어요", "ko-KR", null));

        assertThat(result.run().status()).isEqualTo(ExplorationRunStatus.COMPLETED);
        assertThat(result.run().outcome()).isEqualTo(ExplorationRunOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.run().clarification()).isEqualTo(new ExplorationClarification(
                "region",
                "REGION_MISSING",
                "region",
                null,
                "어느 지역을 둘러보고 싶으신가요?",
                java.util.List.of(),
                true,
                false,
                1,
                3));
        assertThat(dispatcher.dispatchCount).isZero();
        assertThat(store.explorationCount()).isEqualTo(1);
        assertThat(store.turnCount(result.explorationId())).isEqualTo(1);
    }

    @Test
    void canonicalRegionCreatesQueuedRunAndDispatchesOnce() {
        var result = service.create(
                ExplorationActor.member(UUID.randomUUID()),
                new CreateExplorationCommand("한옥과 역사 이야기를 보고 싶어요", "ko-KR", "kr-11-seoul"));

        assertThat(result.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(result.run().outcome()).isNull();
        assertThat(result.regionCode()).isEqualTo("kr-11-seoul");
        assertThat(dispatcher.dispatchCount).isEqualTo(1);
        assertThat(dispatcher.lastRequest.explorationId()).isEqualTo(result.explorationId());
    }

    @Test
    void invalidCreateDoesNotPersistExplorationOrRawTurn() {
        assertThatThrownBy(() -> service.create(
                ExplorationActor.guest("guest-a"),
                new CreateExplorationCommand(" ", "ko-KR", null)))
                .isInstanceOf(ExplorationInputInvalidException.class)
                .hasMessageContaining("query");

        assertThat(store.explorationCount()).isZero();
        assertThat(store.totalTurnCount()).isZero();
        assertThat(dispatcher.dispatchCount).isZero();
    }

    @Test
    void anotherActorCannotReadOrAppendTurn() {
        var owner = ExplorationActor.guest("guest-owner");
        var other = ExplorationActor.guest("guest-other");
        var created = service.create(owner, new CreateExplorationCommand("한옥 질문", "ko-KR", null));

        assertThatThrownBy(() -> service.get(other, created.explorationId()))
                .isInstanceOf(ExplorationNotFoundException.class);
        assertThatThrownBy(() -> service.createTurn(
                other,
                created.explorationId(),
                new CreateExplorationTurnCommand(UUID.randomUUID(), 0, "전주로 갈게요", "kr-45-jeonju", "region")))
                .isInstanceOf(ExplorationNotFoundException.class);

        assertThat(store.turnCount(created.explorationId())).isEqualTo(1);
    }

    @Test
    void turnPersistsInputAndDuplicateClientTurnReturnsOriginalRun() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", null));
        var clientTurnId = UUID.randomUUID();
        var command = new CreateExplorationTurnCommand(clientTurnId, 0, "전주로 갈게요", "kr-45-jeonju", "region");

        var first = service.createTurn(owner, created.explorationId(), command);
        var replay = service.createTurn(owner, created.explorationId(), command);

        assertThat(first.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(replay.run().id()).isEqualTo(first.run().id());
        assertThat(store.turnCount(created.explorationId())).isEqualTo(2);
        assertThat(store.storedQuery(created.explorationId(), clientTurnId)).contains("전주로 갈게요");
        assertThat(dispatcher.dispatchCount).isEqualTo(1);
    }

    @Test
    void duplicateClientTurnWithDifferentClarificationIdConflicts() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", null));
        var clientTurnId = UUID.randomUUID();
        service.createTurn(owner, created.explorationId(),
                new CreateExplorationTurnCommand(clientTurnId, 0, "전주로 갈게요", "kr-45-jeonju", "region"));

        assertThatThrownBy(() -> service.createTurn(owner, created.explorationId(),
                new CreateExplorationTurnCommand(clientTurnId, 0, "전주로 갈게요", "kr-45-jeonju", "stale-region")))
                .isInstanceOf(ExplorationTurnConflictException.class);
    }

    @Test
    void activeRunBlocksNewTurnForSameExploration() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));

        assertThatThrownBy(() -> service.createTurn(
                owner,
                created.explorationId(),
                new CreateExplorationTurnCommand(UUID.randomUUID(), 0, "서울로 바꿀게요", "kr-11-seoul", null)))
                .isInstanceOf(ExplorationActiveRunException.class);

        assertThat(store.turnCount(created.explorationId())).isEqualTo(1);
        assertThat(dispatcher.dispatchCount).isEqualTo(1);
    }

    @Test
    void claimRunMovesQueuedRunToRunningAndTerminalCasKeepsFirstTerminal() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));

        var running = service.claimRun(created.explorationId(), created.run().id(), "INTERPRETING");
        var cancelled = service.cancelRun(created.explorationId(), created.run().id());
        var completedAfterCancel = service.completeRun(
                created.explorationId(),
                created.run().id(),
                ExplorationRunOutcome.INITIAL_BOARD);

        assertThat(running.status()).isEqualTo(ExplorationRunStatus.RUNNING);
        assertThat(running.stage()).isEqualTo("INTERPRETING");
        assertThat(cancelled.status()).isEqualTo(ExplorationRunStatus.CANCELLED);
        assertThat(completedAfterCancel.status()).isEqualTo(ExplorationRunStatus.CANCELLED);
        assertThat(completedAfterCancel.outcome()).isNull();
        assertThat(service.get(owner, created.explorationId()).run().status())
                .isEqualTo(ExplorationRunStatus.CANCELLED);
    }

    @Test
    void terminalCasKeepsCompletedRunWhenCancelArrivesSecond() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));
        service.claimRun(created.explorationId(), created.run().id(), "INTERPRETING");

        var completed = service.completeRun(created.explorationId(), created.run().id(), ExplorationRunOutcome.INITIAL_BOARD);
        var cancelledAfterComplete = service.cancelRun(created.explorationId(), created.run().id());

        assertThat(completed.status()).isEqualTo(ExplorationRunStatus.COMPLETED);
        assertThat(completed.outcome()).isEqualTo(ExplorationRunOutcome.INITIAL_BOARD);
        assertThat(cancelledAfterComplete.status()).isEqualTo(ExplorationRunStatus.COMPLETED);
        assertThat(cancelledAfterComplete.outcome()).isEqualTo(ExplorationRunOutcome.INITIAL_BOARD);
    }

    @Test
    void claimRunRejectsUnknownStageBeforePersistence() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));

        assertThatThrownBy(() -> service.claimRun(created.explorationId(), created.run().id(), "SUMMONING"))
                .isInstanceOf(ExplorationInputInvalidException.class)
                .hasMessageContaining("stage");

        assertThat(service.get(owner, created.explorationId()).run().status())
                .isEqualTo(ExplorationRunStatus.QUEUED);
    }

    @Test
    void invalidTurnDoesNotPersistRawInput() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", null));

        assertThatThrownBy(() -> service.createTurn(
                owner,
                created.explorationId(),
                new CreateExplorationTurnCommand(UUID.randomUUID(), 0, " ", "kr-45-jeonju", "region")))
                .isInstanceOf(ExplorationInputInvalidException.class)
                .hasMessageContaining("query");

        assertThat(store.turnCount(created.explorationId())).isEqualTo(1);
        assertThat(dispatcher.dispatchCount).isZero();
    }

    @Test
    void privacySafetyAndScopeRejectionsDoNotPersistOrDispatch() {
        var owner = ExplorationActor.guest("guest-owner");

        assertThatThrownBy(() -> service.create(owner, new CreateExplorationCommand(
                "010-1234-5678로 연락 가능한 한옥 숙소", "ko-KR", "kr-45-jeonju")))
                .isInstanceOf(ExplorationInputRejectedException.class)
                .hasMessageContaining("PRIVACY_REDACT_REQUIRED");
        assertThatThrownBy(() -> service.create(owner, new CreateExplorationCommand(
                "<script>alert(1)</script> 전주 한옥", "ko-KR", "kr-45-jeonju")))
                .isInstanceOf(ExplorationInputRejectedException.class)
                .hasMessageContaining("SAFETY_BLOCKED");
        assertThatThrownBy(() -> service.create(owner, new CreateExplorationCommand(
                "조선 시대 역사 시험 답안", "ko-KR", "kr-45-jeonju")))
                .isInstanceOf(ExplorationInputRejectedException.class)
                .hasMessageContaining("JOURNEY_SCOPE_UNSUPPORTED");

        assertThat(store.explorationCount()).isZero();
        assertThat(store.totalTurnCount()).isZero();
        assertThat(dispatcher.dispatchCount).isZero();
    }

    @Test
    void customRegionCatalogResolvesDynamicRegionsAndTurnWithoutExplicitRegionCode() {
        var dynamicCatalog = ExplorationRegionCatalog.fromEntries(java.util.List.of(
                new ExplorationRegionCatalog.RegionEntry("kr-datalab-51150", "강릉시", "SIGUNGU", "강원특별자치도"),
                new ExplorationRegionCatalog.RegionEntry("kr-datalab-50", "제주특별자치도", "SIDO")
        ));
        var dynamicService = new ExplorationService(
                store,
                dispatcher,
                CLOCK,
                (actor, state) -> state.owner().equals(actor),
                com.yrootlab.onmaru.journey.events.JourneyRunEventSink.noop(),
                null,
                dynamicCatalog);

        var owner = ExplorationActor.member(UUID.randomUUID());
        var created = dynamicService.create(
                owner,
                new CreateExplorationCommand("강릉 추천해줘", "ko-KR", null));
        assertThat(created.regionCode()).isEqualTo("kr-datalab-51150");
        assertThat(created.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(dispatcher.dispatchCount).isEqualTo(1);

        var clarificationCreated = dynamicService.create(
                owner,
                new CreateExplorationCommand("조용한 고택 둘러보고 싶어요", "ko-KR", null));
        assertThat(clarificationCreated.run().outcome()).isEqualTo(ExplorationRunOutcome.CLARIFICATION_REQUIRED);

        var turnCmd = new CreateExplorationTurnCommand(
                UUID.randomUUID(),
                0,
                "제주도로 갈게요",
                null,
                "region");
        assertThat(dynamicService.willCreateTurnAiRun(owner, clarificationCreated.explorationId(), turnCmd)).isTrue();
        var turnSnapshot = dynamicService.createTurn(owner, clarificationCreated.explorationId(), turnCmd);
        assertThat(turnSnapshot.regionCode()).isEqualTo("kr-datalab-50");
        assertThat(turnSnapshot.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(dispatcher.dispatchCount).isEqualTo(2);
    }

    private static final class RecordingRunDispatcher implements ExplorationRunDispatcher {
        private int dispatchCount;
        private ExplorationRunRequest lastRequest;

        @Override
        public void dispatch(ExplorationRunRequest request) {
            dispatchCount++;
            lastRequest = request;
        }
    }
}
