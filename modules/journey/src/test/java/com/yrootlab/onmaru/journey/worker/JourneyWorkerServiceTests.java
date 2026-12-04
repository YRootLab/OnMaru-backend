package com.yrootlab.onmaru.journey.worker;

import com.yrootlab.onmaru.journey.run.AdvanceRunStageCommand;
import com.yrootlab.onmaru.journey.run.ClaimRunCommand;
import com.yrootlab.onmaru.journey.run.CreateRunCommand;
import com.yrootlab.onmaru.journey.run.FinishRunCommand;
import com.yrootlab.onmaru.journey.run.JourneyRunSnapshot;
import com.yrootlab.onmaru.journey.run.JourneyRunStage;
import com.yrootlab.onmaru.journey.run.JourneyRunStatus;
import com.yrootlab.onmaru.journey.run.JourneyRunStore;
import com.yrootlab.onmaru.journey.run.RunCommandReceipt;
import com.yrootlab.onmaru.journey.run.RunCommandResult;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.CallContext;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ExecutionResult;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.PlanProposal;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.SafeQueryRequest;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ApprovedQueryPlan;
import com.yrootlab.onmaru.journey.worker.plan.AiPlanExecuteClient;
import com.yrootlab.onmaru.journey.worker.plan.PlanExecuteAiProposalClient;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JourneyWorkerServiceTests {

    private static final Instant NOW = Instant.parse("2026-09-16T00:00:00Z");
    private static final UUID RUN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXPLORATION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final RecordingRunStore runStore = new RecordingRunStore();
    private final RecordingResultStore resultStore = new RecordingResultStore();
    private final RecordingTelemetry telemetry = new RecordingTelemetry();
    private final JourneyWorkerRequest request = new JourneyWorkerRequest(
            RUN_ID,
            EXPLORATION_ID,
            "MEMBER:123",
            1,
            "dataset-2026-09-16",
            "seoul-jongno",
            "조용한 한옥 코스",
            1,
            "req-001",
            "4bf92f3577b34da6a3ce929d0e0e4736",
            NOW.plusSeconds(20));

    @Test
    void persistsValidatedResetSignalButSuppressesContextForPlanOnlyAndTimeoutFallback() {
        var source = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.ReportedSource("e1", "place:001", "s", "r", null);
        var claim = new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Claim("c1", "FACT", "근거", null, List.of(source));
        var grounding = new com.yrootlab.onmaru.journey.exploration.GroundingDetails(Map.of("place:001",
                new com.yrootlab.onmaru.journey.exploration.GroundingDetails.Place(List.of(claim))), List.of(), null, null, List.of());
        for (String scenario : List.of("RESET", "PLAN_ONLY", "TIMEOUT")) {
            var results = new RecordingResultStore();
            var plan = new JourneyWorkerPlan(List.of("place:001"), "PROPOSAL")
                    .withNeedState(Map.of("what", List.of("QUIET")))
                    .withContextTransition(com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition.RESET);
            var generated = "PLAN_ONLY".equals(scenario) ? plan : plan.withGrounding(grounding);
            var service = new JourneyWorkerService(new RecordingRunStore(),
                    ignored -> new CandidatePayload("catalog", List.of(new JourneyCandidate("place:001"))),
                    (ignored, candidates) -> {
                        if ("TIMEOUT".equals(scenario)) throw new AiProposalException(WorkerDegradedReason.AI_TIMEOUT);
                        return generated;
                    }, ignored -> generated, results, telemetry);
            service.process(request);
            assertThat(results.commands).hasSize(1);
            assertThat(results.commands.getFirst().updatesContext()).isEqualTo("RESET".equals(scenario));
            if ("RESET".equals(scenario)) {
                assertThat(results.commands.getFirst().contextTransition()).isEqualTo(com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition.RESET);
                assertThat(results.commands.getFirst().needState()).containsEntry("what", List.of("QUIET"));
            } else assertThat(results.commands.getFirst().needState()).isEmpty();
        }
    }

    @Test
    void completesBaselineWhenAiTimesOutAfterCandidateRetrieval() {
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload(
                        "dataset-2026-09-16",
                        List.of(new JourneyCandidate("place:001"), new JourneyCandidate("place:002"))),
                (actualRequest, ignored) -> {
                    assertThat(actualRequest.requestId()).isEqualTo("req-001");
                    throw new AiProposalException(WorkerDegradedReason.AI_TIMEOUT);
                },
                candidates -> new JourneyWorkerPlan(List.of("place:001", "place:002"), "INITIAL_BOARD"),
                resultStore,
                telemetry);

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.COMPLETED_BASELINE);
        assertThat(resultStore.commands).containsExactly(new PersistJourneyResultCommand(
                RUN_ID,
                EXPLORATION_ID,
                1,
                JourneyResultEngine.BASELINE,
                WorkerDegradedReason.AI_TIMEOUT,
                List.of("place:001", "place:002"),
                "INITIAL_BOARD"));
        assertThat(runStore.finished).hasSize(1);
        assertThat(runStore.finished.get(0).terminalStatus()).isEqualTo(JourneyRunStatus.COMPLETED);
        assertThat(runStore.finished.get(0).outcome()).isEqualTo("INITIAL_BOARD");
        assertThat(telemetry.events).contains(new WorkerTelemetryEvent(
                "journey.worker.completed",
                Map.of(
                        "run.id", RUN_ID.toString(),
                        "engine", "BASELINE",
                        "degraded.reason", "AI_TIMEOUT")));
    }

    @Test
    void completesBaselineWhenAiQuotaIsExceeded() {
        var eventBuffer = new com.yrootlab.onmaru.journey.events.JourneyRunEventBuffer(
                8, java.time.Duration.ofSeconds(15));
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload(
                        "dataset-2026-09-16",
                        List.of(new JourneyCandidate("place:001"))),
                (actualRequest, ignored) -> {
                    assertThat(actualRequest.traceId()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
                    throw new AiProposalException(WorkerDegradedReason.AI_QUOTA_EXCEEDED, 12_000L);
                },
                candidates -> new JourneyWorkerPlan(List.of("place:001"), "INITIAL_BOARD"),
                resultStore,
                telemetry,
                eventBuffer,
                Clock.fixed(NOW, ZoneOffset.UTC));

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.COMPLETED_BASELINE);
        assertThat(resultStore.commands.get(0).engine()).isEqualTo(JourneyResultEngine.BASELINE);
        assertThat(resultStore.commands.get(0).degradedReason()).isEqualTo(WorkerDegradedReason.AI_QUOTA_EXCEEDED);
        assertThat(runStore.finished).singleElement().satisfies(finish -> {
            assertThat(finish.terminalStatus()).isEqualTo(JourneyRunStatus.COMPLETED);
            assertThat(finish.outcome()).isEqualTo("INITIAL_BOARD");
            assertThat(finish.engine()).isEqualTo("BASELINE");
            assertThat(finish.degradedReason()).isEqualTo("AI_QUOTA_EXCEEDED");
            assertThat(finish.retryAfterMs()).isEqualTo(12_000L);
        });
        assertThat(eventBuffer.replay(RUN_ID, null).events().getLast().data())
                .contains("\"status\":\"COMPLETED\"", "\"outcome\":\"INITIAL_BOARD\"", "\"retryAfterMs\":12000");
    }

    @Test
    void failsExplicitlyWhenAiQuotaIsExceededAndNoSafeBaselineExists() {
        var eventBuffer = new com.yrootlab.onmaru.journey.events.JourneyRunEventBuffer(
                8, java.time.Duration.ofSeconds(15));
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload("dataset-2026-09-16", List.of()),
                (actualRequest, ignored) -> {
                    throw new AiProposalException(WorkerDegradedReason.AI_QUOTA_EXCEEDED, 15_000L);
                },
                candidates -> new JourneyWorkerPlan(List.of(), "INITIAL_BOARD"),
                resultStore,
                telemetry,
                eventBuffer,
                Clock.fixed(NOW, ZoneOffset.UTC));

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.FAILED);
        assertThat(resultStore.commands).isEmpty();
        assertThat(runStore.finished).singleElement().satisfies(finish -> {
            assertThat(finish.terminalStatus()).isEqualTo(JourneyRunStatus.FAILED);
            assertThat(finish.outcome()).isNull();
            assertThat(finish.errorCode()).isEqualTo("AI_QUOTA_EXCEEDED");
            assertThat(finish.degradedReason()).isEqualTo("AI_QUOTA_EXCEEDED");
            assertThat(finish.retryAfterMs()).isEqualTo(15_000L);
        });
        var terminal = eventBuffer.replay(RUN_ID, null).events().getLast();
        assertThat(terminal.type().wireName()).isEqualTo("run.terminal");
        assertThat(terminal.closeAfterSend()).isTrue();
        assertThat(terminal.data()).contains(
                "\"status\":\"FAILED\"",
                "\"outcome\":null",
                "\"errorCode\":\"AI_QUOTA_EXCEEDED\"",
                "\"retryAfterMs\":15000");
        assertThat(telemetry.events).contains(new WorkerTelemetryEvent(
                "journey.worker.failed",
                Map.of(
                        "run.id", RUN_ID.toString(),
                        "engine", "BASELINE",
                        "degraded.reason", "AI_QUOTA_EXCEEDED",
                        "retry.after.ms", "15000")));
    }

    @Test
    void failsExplicitlyWhenStaleHeartbeatOrZeroFactsLeavesNoSafeBaseline() {
        var eventBuffer = new com.yrootlab.onmaru.journey.events.JourneyRunEventBuffer(
                8, java.time.Duration.ofSeconds(15));
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload("dataset-2026-09-16", List.of()),
                (actualRequest, ignored) -> {
                    throw new AiProposalException(WorkerDegradedReason.AI_SERVICE_UNAVAILABLE);
                },
                candidates -> new JourneyWorkerPlan(List.of(), "INITIAL_BOARD"),
                resultStore,
                telemetry,
                eventBuffer,
                Clock.fixed(NOW, ZoneOffset.UTC));

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.FAILED);
        assertThat(resultStore.commands).isEmpty();
        assertThat(runStore.finished.get(0).terminalStatus()).isEqualTo(JourneyRunStatus.FAILED);
        assertThat(runStore.finished.get(0).errorCode()).isEqualTo("AI_SERVICE_UNAVAILABLE");
        assertThat(eventBuffer.replay(RUN_ID, null).events().getLast().data())
                .contains("\"status\":\"FAILED\"", "\"errorCode\":\"AI_SERVICE_UNAVAILABLE\"");
    }

    @Test
    void planExecuteTimeoutFlowsThroughWorkerBaselinePersistence() {
        var planExecuteClient = new PlanExecuteAiProposalClient(
                new AiPlanExecuteClient() {
                    @Override
                    public PlanProposal plan(SafeQueryRequest safeQuery, CallContext context) {
                        throw new AiProposalException(WorkerDegradedReason.AI_TIMEOUT);
                    }

                    @Override
                    public ExecutionResult execute(ApprovedQueryPlan plan, CallContext context, String progressToken) {
                        throw new AssertionError("execute must not run after plan timeout");
                    }
                },
                (safeQuery, plan, versions) -> { throw new AssertionError("authority gate must not run"); },
                (workerRequest, candidates) -> new SafeQueryRequest(
                        "ai-safe-query.v1", workerRequest.runId(), "safe query", null, null, null, null),
                () -> { throw new AssertionError("versions must not be read"); },
                (binding, deadline) -> { throw new AssertionError("binding must not be stored"); },
                (binding, deadline) -> { throw new AssertionError("grant must not be issued"); },
                (binding, deadline) -> { throw new AssertionError("progress token must not be issued"); },
                (binding, result, candidates) -> { throw new AssertionError("result must not be mapped"); },
                Clock.fixed(NOW, ZoneOffset.UTC));
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload(
                        "dataset-2026-09-16", List.of(new JourneyCandidate("place:001"))),
                planExecuteClient,
                candidates -> new JourneyWorkerPlan(List.of("place:001"), "INITIAL_BOARD"),
                resultStore,
                telemetry);

        assertThat(service.process(request)).isEqualTo(JourneyWorkerOutcome.COMPLETED_BASELINE);
        assertThat(resultStore.commands.get(0).degradedReason()).isEqualTo(WorkerDegradedReason.AI_TIMEOUT);
        assertThat(resultStore.commands.get(0).engine()).isEqualTo(JourneyResultEngine.BASELINE);
    }

    @Test
    void discardsLateResultWithoutTerminalOverwriteWhenPersistSeesTerminalRun() {
        resultStore.nextResult = PersistJourneyResultResult.DISCARDED_TERMINAL;
        var service = new JourneyWorkerService(
                runStore,
                ignored -> new CandidatePayload(
                        "dataset-2026-09-16",
                        List.of(new JourneyCandidate("place:001"))),
                (actualRequest, ignored) -> new JourneyWorkerPlan(List.of("place:001"), "PROPOSAL"),
                candidates -> new JourneyWorkerPlan(List.of("place:001"), "INITIAL_BOARD"),
                resultStore,
                telemetry);

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.DISCARDED_LATE_RESULT);
        assertThat(resultStore.commands).hasSize(1);
        assertThat(runStore.finished).isEmpty();
        assertThat(telemetry.events).contains(new WorkerTelemetryEvent(
                "journey.worker.late_result_discarded",
                Map.of(
                        "run.id", RUN_ID.toString(),
                        "reason", "DISCARDED_TERMINAL")));
    }

    @Test
    void skipsCandidatePreloadAndPersistsPlacesOutsidePreFetchWhenClientOptsOut() {
        var aiClient = new AiProposalClient() {
            @Override
            public boolean requiresCandidatePreload() {
                return false;
            }

            @Override
            public JourneyWorkerPlan propose(JourneyWorkerRequest actualRequest, CandidatePayload candidates) {
                assertThat(candidates.candidates()).isEmpty();
                return new JourneyWorkerPlan(
                        List.of("p-jeonju-gyeonggijeon", "p-jeonju-hyanggyo"),
                        "PROPOSAL",
                        Map.of(
                                "p-jeonju-gyeonggijeon", "조선 태조 어진을 모신 공간",
                                "p-jeonju-hyanggyo", "고즈넉한 향교 산책 코스"),
                        "전주 역사 한옥 하루 코스");
            }
        };
        var service = new JourneyWorkerService(
                runStore,
                ignored -> {
                    throw new AssertionError("candidateProvider must not be called when AI succeeds without preload");
                },
                aiClient,
                candidates -> {
                    throw new AssertionError("baselinePlanner must not be called on LLM success");
                },
                resultStore,
                telemetry);

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.COMPLETED_LLM);
        assertThat(resultStore.commands).containsExactly(new PersistJourneyResultCommand(
                RUN_ID,
                EXPLORATION_ID,
                1,
                JourneyResultEngine.LLM,
                null,
                List.of("p-jeonju-gyeonggijeon", "p-jeonju-hyanggyo"),
                "PROPOSAL",
                Map.of(
                        "p-jeonju-gyeonggijeon", "조선 태조 어진을 모신 공간",
                        "p-jeonju-hyanggyo", "고즈넉한 향교 산책 코스"),
                "전주 역사 한옥 하루 코스"));
        assertThat(runStore.finished).hasSize(1);
        assertThat(runStore.finished.get(0).outcome()).isEqualTo("PROPOSAL");
    }

    @Test
    void retrievesBaselineCandidatesOnlyWhenPlanExecuteClientFails() {
        var retrieveCalls = new java.util.concurrent.atomic.AtomicInteger();
        var aiClient = new AiProposalClient() {
            @Override
            public boolean requiresCandidatePreload() {
                return false;
            }

            @Override
            public JourneyWorkerPlan propose(JourneyWorkerRequest actualRequest, CandidatePayload candidates) {
                assertThat(candidates.candidates()).isEmpty();
                throw new AiProposalException(WorkerDegradedReason.AI_SERVICE_UNAVAILABLE);
            }
        };
        var service = new JourneyWorkerService(
                runStore,
                ignored -> {
                    retrieveCalls.incrementAndGet();
                    return new CandidatePayload(
                            "dataset-2026-09-16",
                            List.of(new JourneyCandidate("p-baseline-1")));
                },
                aiClient,
                candidates -> new JourneyWorkerPlan(List.of("p-baseline-1"), "INITIAL_BOARD"),
                resultStore,
                telemetry);

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.COMPLETED_BASELINE);
        assertThat(retrieveCalls.get()).isEqualTo(1);
        assertThat(resultStore.commands).hasSize(1);
        assertThat(resultStore.commands.get(0).engine()).isEqualTo(JourneyResultEngine.BASELINE);
        assertThat(resultStore.commands.get(0).degradedReason()).isEqualTo(WorkerDegradedReason.AI_SERVICE_UNAVAILABLE);
        assertThat(resultStore.commands.get(0).orderedRefs()).containsExactly("p-baseline-1");
    }

    @Test
    void completesClarificationRequiredWithoutPersistingBoardAndPreservesClarification() {
        var clarification = new com.yrootlab.onmaru.journey.exploration.ExplorationClarification(
                "CHOOSE_TARGET",
                "AMBIGUOUS_TARGET",
                "어느 장소를 기준으로 안내해 드릴까요?",
                true);
        var aiClient = new AiProposalClient() {
            @Override
            public boolean requiresCandidatePreload() {
                return false;
            }

            @Override
            public JourneyWorkerPlan propose(JourneyWorkerRequest actualRequest, CandidatePayload candidates) {
                return JourneyWorkerPlan.clarificationRequired(clarification);
            }
        };
        var service = new JourneyWorkerService(
                runStore,
                ignored -> {
                    throw new AssertionError("candidateProvider must not be called");
                },
                aiClient,
                candidates -> {
                    throw new AssertionError("baselinePlanner must not be called");
                },
                resultStore,
                telemetry);

        var outcome = service.process(request);

        assertThat(outcome).isEqualTo(JourneyWorkerOutcome.COMPLETED_LLM);
        assertThat(resultStore.commands).isEmpty();
        assertThat(runStore.advanced)
                .extracting(AdvanceRunStageCommand::nextStage)
                .doesNotContain(JourneyRunStage.PERSISTING);
        assertThat(runStore.finished).hasSize(1);
        assertThat(runStore.finished.get(0).terminalStatus()).isEqualTo(JourneyRunStatus.COMPLETED);
        assertThat(runStore.finished.get(0).outcome()).isEqualTo("CLARIFICATION_REQUIRED");
        assertThat(runStore.finished.get(0).clarification()).isEqualTo(clarification);
    }

    private static final class RecordingRunStore implements JourneyRunStore {
        final List<ClaimRunCommand> claimed = new ArrayList<>();
        final List<AdvanceRunStageCommand> advanced = new ArrayList<>();
        final List<FinishRunCommand> finished = new ArrayList<>();

        @Override
        public RunCommandResult create(CreateRunCommand command) {
            throw new UnsupportedOperationException();
        }

        @Override
        public RunCommandResult claim(ClaimRunCommand command) {
            claimed.add(command);
            return result(JourneyRunStatus.RUNNING, null, 2);
        }

        @Override
        public RunCommandResult advance(AdvanceRunStageCommand command) {
            advanced.add(command);
            return result(JourneyRunStatus.RUNNING, command.nextStage(), command.expectedGeneration() + 1);
        }

        @Override
        public RunCommandResult finish(FinishRunCommand command) {
            finished.add(command);
            return result(command.terminalStatus(), null, command.expectedGeneration() + 1);
        }

        @Override
        public Optional<JourneyRunSnapshot> find(UUID runId, String actorKey) {
            return Optional.of(new JourneyRunSnapshot(
                    runId,
                    EXPLORATION_ID,
                    actorKey,
                    1,
                    JourneyRunStatus.RUNNING,
                    JourneyRunStage.RETRIEVING,
                    null,
                    NOW,
                    NOW.plusSeconds(20),
                    NOW.plusSeconds(1),
                    2,
                    null,
                    "LLM"));
        }

        private RunCommandResult result(JourneyRunStatus status, JourneyRunStage stage, int generation) {
            return new RunCommandResult(
                    new RunCommandReceipt(RUN_ID, status, stage, null, generation),
                    false);
        }
    }

    private static final class RecordingResultStore implements JourneyResultStore {
        final List<PersistJourneyResultCommand> commands = new ArrayList<>();
        PersistJourneyResultResult nextResult = PersistJourneyResultResult.PERSISTED;

        @Override
        public PersistJourneyResultResult persist(PersistJourneyResultCommand command) {
            commands.add(command);
            return nextResult;
        }
    }

    private static final class RecordingTelemetry implements JourneyWorkerTelemetry {
        final List<WorkerTelemetryEvent> events = new ArrayList<>();

        @Override
        public void record(WorkerTelemetryEvent event) {
            events.add(event);
        }
    }
}
