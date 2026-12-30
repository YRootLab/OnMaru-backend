package com.yrootlab.onmaru.journey.worker;

import com.yrootlab.onmaru.journey.run.AdvanceRunStageCommand;
import com.yrootlab.onmaru.journey.run.ClaimRunCommand;
import com.yrootlab.onmaru.journey.run.FinishRunCommand;
import com.yrootlab.onmaru.journey.run.JourneyRunStage;
import com.yrootlab.onmaru.journey.run.JourneyRunStatus;
import com.yrootlab.onmaru.journey.run.JourneyRunStore;
import com.yrootlab.onmaru.journey.run.RunCommandReceipt;
import com.yrootlab.onmaru.journey.run.RunTransitionConflictException;
import com.yrootlab.onmaru.journey.events.JourneyRunEventSink;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class JourneyWorkerService {

    private final JourneyRunStore runStore;
    private final JourneyCandidateProvider candidateProvider;
    private final AiProposalClient aiProposalClient;
    private final BaselinePlanner baselinePlanner;
    private final JourneyResultStore resultStore;
    private final JourneyWorkerTelemetry telemetry;
    private final JourneyRunEventSink eventSink;
    private final Clock clock;
    private final CreditSettlementPort creditSettlement;

    public JourneyWorkerService(
            JourneyRunStore runStore,
            JourneyCandidateProvider candidateProvider,
            AiProposalClient aiProposalClient,
            BaselinePlanner baselinePlanner,
            JourneyResultStore resultStore,
            JourneyWorkerTelemetry telemetry) {
        this(runStore, candidateProvider, aiProposalClient, baselinePlanner, resultStore, telemetry,
                JourneyRunEventSink.noop(), Clock.systemUTC(), CreditSettlementPort.NOOP);
    }

    public JourneyWorkerService(
            JourneyRunStore runStore, JourneyCandidateProvider candidateProvider,
            AiProposalClient aiProposalClient, BaselinePlanner baselinePlanner,
            JourneyResultStore resultStore, JourneyWorkerTelemetry telemetry,
            JourneyRunEventSink eventSink, Clock clock) {
        this(runStore, candidateProvider, aiProposalClient, baselinePlanner, resultStore, telemetry, eventSink, clock, CreditSettlementPort.NOOP);
    }

    public JourneyWorkerService(
            JourneyRunStore runStore, JourneyCandidateProvider candidateProvider,
            AiProposalClient aiProposalClient, BaselinePlanner baselinePlanner,
            JourneyResultStore resultStore, JourneyWorkerTelemetry telemetry,
            JourneyRunEventSink eventSink, Clock clock, CreditSettlementPort creditSettlement) {
        this.runStore = runStore;
        this.candidateProvider = candidateProvider;
        this.aiProposalClient = aiProposalClient;
        this.baselinePlanner = baselinePlanner;
        this.resultStore = resultStore;
        this.telemetry = telemetry;
        this.eventSink = eventSink;
        this.clock = clock;
        this.creditSettlement = creditSettlement == null ? CreditSettlementPort.NOOP : creditSettlement;
    }

    public JourneyWorkerOutcome process(JourneyWorkerRequest request) {
        requireRequest(request);
        try {
            recordStarted(request);
            var receipt = claim(request);
            receipt = advance(request, receipt, null, JourneyRunStage.INTERPRETING);
            if (!isRunning(request)) {
                return cancelled(request);
            }
            boolean preloadCandidates = aiProposalClient.requiresCandidatePreload();
            CandidatePayload candidates = new CandidatePayload(request.datasetRevision(), java.util.List.of());
            if (preloadCandidates) {
                candidates = candidateProvider.retrieve(request);
                recordCandidatesRetrieved(request, candidates);
                if (!isRunning(request)) {
                    return cancelled(request);
                }
            }
            receipt = advance(request, receipt, JourneyRunStage.INTERPRETING, JourneyRunStage.RETRIEVING);

            WorkerDegradedReason degradedReason = null;
            JourneyResultEngine engine = JourneyResultEngine.LLM;
            JourneyWorkerPlan plan;
            long retryAfterMs = 0L;
            int aiGeneration = receipt.generation();
            try {
                plan = aiProposalClient.propose(request, candidates, text -> {
                    var current = runStore.find(request.runId(), request.actorKey());
                    if (current.isPresent() && current.get().status() == JourneyRunStatus.RUNNING
                            && current.get().generation() == aiGeneration
                            && clock.instant().isBefore(request.deadlineAt())
                            && clock.instant().isBefore(current.get().deadlineAt())) {
                        eventSink.textDelta(request.runId(), text);
                    }
                });
                var allowed = candidates.candidates().stream().map(JourneyCandidate::ref).collect(java.util.stream.Collectors.toSet());
                if (plan == null || plan.outcome() == null || plan.outcome().isBlank()
                        || plan.orderedRefs().size() > 12
                        || (preloadCandidates && !allowed.containsAll(plan.orderedRefs()))
                        || new java.util.HashSet<>(plan.orderedRefs()).size() != plan.orderedRefs().size()) {
                    throw new AiProposalException(WorkerDegradedReason.AI_INVALID_RESPONSE);
                }
            } catch (AiProposalException exception) {
                retryAfterMs = exception.retryAfterMs();
                if (!preloadCandidates) {
                    candidates = candidateProvider.retrieve(request);
                    recordCandidatesRetrieved(request, candidates);
                }
                degradedReason = exception.degradedReason();
                engine = JourneyResultEngine.BASELINE;
                plan = baselinePlanner.plan(candidates, request.queryText());
            }

            if (!isRunning(request)) {
                return cancelled(request);
            }
            if (degradedReason != null && (plan == null || plan.orderedRefs().isEmpty())) {
                runStore.finish(new FinishRunCommand(
                        UUID.randomUUID(),
                        request.actorKey(),
                        request.runId(),
                        requestHash(request, "finish"),
                        receipt.generation(),
                        JourneyRunStatus.FAILED,
                        null,
                        degradedReason.name(),
                        clock.instant(),
                        null,
                        engine.name(),
                        degradedReason.name(),
                        retryAfterMs));
                eventSink.terminal(request.runId(), "FAILED", null, degradedReason.name(), retryAfterMs);
                creditSettlement.settle(request, null, false);
                recordFailed(request, engine, degradedReason, retryAfterMs);
                return JourneyWorkerOutcome.FAILED;
            }
            if (!"CLARIFICATION_REQUIRED".equals(plan.outcome())) {
                // SELECTING_EVIDENCE, GENERATING, and VALIDATING come from AI progress while the AI call is in flight.
                receipt = advance(request, receipt, JourneyRunStage.RETRIEVING, JourneyRunStage.PERSISTING);
                var persistResult = resultStore.persist(new PersistJourneyResultCommand(
                        request.runId(),
                        request.explorationId(),
                        request.baseVersion(),
                        engine,
                        degradedReason,
                        plan.orderedRefs(),
                        plan.outcome(),
                        plan.placeReasons(),
                        plan.summaryText(),
                        plan.resultReason(), plan.diagnostics(), plan.grounding(),
                        (engine == JourneyResultEngine.LLM && degradedReason == null && plan.grounding() != null
                                && !plan.grounding().places().isEmpty() && "PROPOSAL".equals(plan.outcome()))
                                ? plan.needState() : Map.of(),
                        engine == JourneyResultEngine.LLM && degradedReason == null ? plan.contextTransition() : null));
                if (persistResult != PersistJourneyResultResult.PERSISTED) {
                    recordLateDiscard(request, persistResult);
                    return JourneyWorkerOutcome.DISCARDED_LATE_RESULT;
                }
            }

            if (!isRunning(request)) {
                return cancelled(request);
            }
            runStore.finish(new FinishRunCommand(
                    UUID.randomUUID(),
                    request.actorKey(),
                    request.runId(),
                    requestHash(request, "finish"),
                    receipt.generation(),
                    JourneyRunStatus.COMPLETED,
                    plan.outcome(),
                    null,
                    clock.instant(),
                    plan.clarification(),
                    engine.name(),
                    degradedReason == null ? null : degradedReason.name(),
                    retryAfterMs));
            eventSink.terminal(request.runId(), "COMPLETED", plan.outcome(), null, retryAfterMs);
            creditSettlement.settle(request, plan.outcome(), true);
            recordCompleted(request, engine, degradedReason);
            return engine == JourneyResultEngine.BASELINE
                    ? JourneyWorkerOutcome.COMPLETED_BASELINE
                    : JourneyWorkerOutcome.COMPLETED_LLM;
        } catch (RunTransitionConflictException exception) {
            return cancelled(request);
        }
    }

    private boolean isRunning(JourneyWorkerRequest request) {
        return runStore.find(request.runId(), request.actorKey())
                .map(snapshot -> snapshot.status() == JourneyRunStatus.RUNNING)
                .orElse(false);
    }

    private JourneyWorkerOutcome cancelled(JourneyWorkerRequest request) {
        creditSettlement.settle(request, null, false);
        telemetry.record(new WorkerTelemetryEvent(
                "journey.worker.cancelled_or_expired",
                Map.of("run.id", request.runId().toString())));
        return JourneyWorkerOutcome.DISCARDED_LATE_RESULT;
    }

    private RunCommandReceipt claim(JourneyWorkerRequest request) {
        return runStore.claim(new ClaimRunCommand(
                UUID.randomUUID(),
                request.actorKey(),
                request.runId(),
                requestHash(request, "claim"),
                request.expectedGeneration(),
                clock.instant())).receipt();
    }

    private RunCommandReceipt advance(
            JourneyWorkerRequest request,
            RunCommandReceipt receipt,
            JourneyRunStage expectedStage,
            JourneyRunStage nextStage) {
        var advanced = runStore.advance(new AdvanceRunStageCommand(
                UUID.randomUUID(),
                request.actorKey(),
                request.runId(),
                requestHash(request, "advance:" + nextStage),
                receipt.generation(),
                expectedStage,
                nextStage)).receipt();
        eventSink.stage(request.runId(), "RUNNING", nextStage.name());
        return advanced;
    }

    private void recordCompleted(
            JourneyWorkerRequest request,
            JourneyResultEngine engine,
            WorkerDegradedReason degradedReason) {
        var attributes = new LinkedHashMap<String, String>();
        attributes.put("run.id", request.runId().toString());
        attributes.put("engine", engine.name());
        if (degradedReason != null) {
            attributes.put("degraded.reason", degradedReason.name());
        }
        telemetry.record(new WorkerTelemetryEvent("journey.worker.completed", attributes));
    }

    private void recordFailed(
            JourneyWorkerRequest request,
            JourneyResultEngine engine,
            WorkerDegradedReason degradedReason,
            long retryAfterMs) {
        var attributes = new LinkedHashMap<String, String>();
        attributes.put("run.id", request.runId().toString());
        attributes.put("engine", engine.name());
        attributes.put("degraded.reason", degradedReason.name());
        if (retryAfterMs > 0L) {
            attributes.put("retry.after.ms", Long.toString(retryAfterMs));
        }
        telemetry.record(new WorkerTelemetryEvent("journey.worker.failed", attributes));
    }

    private void recordStarted(JourneyWorkerRequest request) {
        telemetry.record(new WorkerTelemetryEvent(
                "journey.worker.started",
                Map.of("run.id", request.runId().toString())));
    }

    private void recordCandidatesRetrieved(JourneyWorkerRequest request, CandidatePayload candidates) {
        telemetry.record(new WorkerTelemetryEvent(
                "journey.worker.candidates_retrieved",
                Map.of(
                        "run.id", request.runId().toString(),
                        "candidate.count", Integer.toString(candidates.candidates().size()))));
    }

    private void recordLateDiscard(JourneyWorkerRequest request, PersistJourneyResultResult persistResult) {
        telemetry.record(new WorkerTelemetryEvent(
                "journey.worker.late_result_discarded",
                Map.of(
                        "run.id", request.runId().toString(),
                        "reason", persistResult.name())));
    }

    private String requestHash(JourneyWorkerRequest request, String operation) {
        return request.runId() + ":" + request.baseVersion() + ":" + operation;
    }

    private void requireRequest(JourneyWorkerRequest request) {
        if (request == null || request.runId() == null || request.explorationId() == null
                || request.actorKey() == null || request.actorKey().isBlank()
                || request.expectedGeneration() < 1 || request.deadlineAt() == null) {
            throw new IllegalArgumentException("journey worker request is invalid");
        }
    }
}
