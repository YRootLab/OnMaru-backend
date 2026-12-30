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
    void englishRequestCreatesQueuedRunWithoutLosingTheQuery() {
        var result = service.create(ExplorationActor.guest("guest-en"),
                new CreateExplorationCommand("Recommend quiet hanoks in Seoul", "en-US", null));
        assertThat(result.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(dispatcher.dispatchCount).isEqualTo(1);
    }

    @Test
    void missingRegionDelegatesToAiRunInsteadOfSpringClarification() {
        // 지역 이해는 AI 엔진이 담당한다(#940). Spring은 지역이 없어도 자체 clarification을 만들지 않는다.
        var result = service.create(
                ExplorationActor.guest("guest-a"),
                new CreateExplorationCommand("조용한 한옥 여행을 하고 싶어요", "ko-KR", null));

        assertThat(result.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(result.run().outcome()).isNull();
        assertThat(result.run().clarification()).isNull();
        assertThat(dispatcher.dispatchCount).isEqualTo(1);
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
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));
        var ready = completeInitialRun(owner, created);
        var clientTurnId = UUID.randomUUID();
        var command = new CreateExplorationTurnCommand(clientTurnId, ready.stateVersion(), "전주로 갈게요", "kr-45-jeonju", null);

        var first = service.createTurn(owner, created.explorationId(), command);
        var replay = service.createTurn(owner, created.explorationId(), command);

        assertThat(first.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(replay.run().id()).isEqualTo(first.run().id());
        assertThat(store.turnCount(created.explorationId())).isEqualTo(2);
        assertThat(store.storedQuery(created.explorationId(), clientTurnId)).contains("전주로 갈게요");
        assertThat(dispatcher.dispatchCount).isEqualTo(2);
    }

    @Test
    void duplicateClientTurnWithDifferentClarificationIdConflicts() {
        var owner = ExplorationActor.guest("guest-owner");
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));
        var ready = completeInitialRun(owner, created);
        var clientTurnId = UUID.randomUUID();
        service.createTurn(owner, created.explorationId(),
                new CreateExplorationTurnCommand(clientTurnId, ready.stateVersion(), "전주로 갈게요", "kr-45-jeonju", null));

        assertThatThrownBy(() -> service.createTurn(owner, created.explorationId(),
                new CreateExplorationTurnCommand(clientTurnId, ready.stateVersion(), "전주로 갈게요", "stale-region", null)))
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
        var created = service.create(owner, new CreateExplorationCommand("첫 한옥 질문", "ko-KR", "kr-45-jeonju"));
        var ready = completeInitialRun(owner, created);
        int dispatchesBefore = dispatcher.dispatchCount;

        assertThatThrownBy(() -> service.createTurn(
                owner,
                created.explorationId(),
                new CreateExplorationTurnCommand(UUID.randomUUID(), ready.stateVersion(), " ", "kr-45-jeonju", null)))
                .isInstanceOf(ExplorationInputInvalidException.class)
                .hasMessageContaining("query");

        assertThat(store.turnCount(created.explorationId())).isEqualTo(1);
        assertThat(dispatcher.dispatchCount).isEqualTo(dispatchesBefore);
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

        // 지역이 없으면 Spring은 clarification을 만들지 않고 AI run으로 위임한다(#940).
        var delegated = dynamicService.create(
                owner,
                new CreateExplorationCommand("조용한 고택 둘러보고 싶어요", "ko-KR", null));
        assertThat(delegated.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(delegated.run().outcome()).isNull();
        assertThat(dispatcher.dispatchCount).isEqualTo(2);

        // AI가 지역을 되묻고 run을 끝낸 상태에서 사용자가 지역을 골라 턴을 보낸다.
        dynamicService.claimRun(delegated.explorationId(), delegated.run().id(), "INTERPRETING");
        dynamicService.completeRun(delegated.explorationId(), delegated.run().id(), ExplorationRunOutcome.CLARIFICATION_REQUIRED);
        int version = dynamicService.get(owner, delegated.explorationId()).stateVersion();

        var turnCmd = new CreateExplorationTurnCommand(
                UUID.randomUUID(),
                version,
                "제주도로 갈게요",
                null,
                null);
        assertThat(dynamicService.willCreateTurnAiRun(owner, delegated.explorationId(), turnCmd)).isTrue();
        var turnSnapshot = dynamicService.createTurn(owner, delegated.explorationId(), turnCmd);
        assertThat(turnSnapshot.regionCode()).isEqualTo("kr-datalab-50");
        assertThat(turnSnapshot.run().status()).isEqualTo(ExplorationRunStatus.QUEUED);
        assertThat(dispatcher.dispatchCount).isEqualTo(3);
    }

    private ExplorationSnapshot completeInitialRun(ExplorationActor owner, ExplorationSnapshot created) {
        service.claimRun(created.explorationId(), created.run().id(), "INTERPRETING");
        service.completeRun(created.explorationId(), created.run().id(), ExplorationRunOutcome.INITIAL_BOARD);
        return service.get(owner, created.explorationId());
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
