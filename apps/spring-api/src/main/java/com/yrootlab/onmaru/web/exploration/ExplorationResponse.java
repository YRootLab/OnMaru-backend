package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.journey.exploration.ExplorationClarification;
import com.yrootlab.onmaru.journey.exploration.ExplorationRun;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunOutcome;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.exploration.ExplorationSnapshot;
import com.yrootlab.onmaru.journey.exploration.PersistedExplorationBoard;
import com.yrootlab.onmaru.journey.actions.JourneyActionState;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.ExplorationSafeContext;
import com.yrootlab.onmaru.operations.credit.CreditProjection;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

record ExplorationResponse(
        String schemaVersion,
        UUID explorationId,
        int stateVersion,
        Object board,
        List<Object> pinnedRefs,
        List<Object> excludedRefs,
        List<Object> unavailableRefs,
        Map<String, Object> execution,
        RunResponse latestRun,
        NeedStateResponse needState,
        CreditProjection credit,
        Object pendingProposal,
        List<Object> recentHistory,
        Instant updatedAt) {

    static ExplorationResponse from(ExplorationSnapshot snapshot) {
        return from(snapshot, ExplorationSnapshotHydrator.HydratedSnapshot.empty(snapshot));
    }

    static ExplorationResponse from(
            ExplorationSnapshot snapshot,
            ExplorationSnapshotHydrator.HydratedSnapshot hydrated) {
        return new ExplorationResponse(
                "1.2",
                snapshot.explorationId(),
                snapshot.stateVersion(),
                hydrated.board(),
                List.of(),
                List.of(),
                hydrated.unavailableRefs(),
                hydrated.execution(),
                RunResponse.from(snapshot),
                null,
                null,
                null,
                List.of(),
                snapshot.updatedAt());
    }

    static ExplorationResponse from(
            ExplorationSnapshot snapshot,
            ExplorationSnapshotHydrator.HydratedSnapshot hydrated,
            JourneyActionState actions) {
        return from(snapshot, hydrated, actions, null);
    }

    static ExplorationResponse from(
            ExplorationSnapshot snapshot,
            ExplorationSnapshotHydrator.HydratedSnapshot hydrated,
            JourneyActionState actions,
            CreditProjection credit) {
        return from(snapshot, hydrated, actions, credit, null);
    }

    static ExplorationResponse from(
            ExplorationSnapshot snapshot,
            ExplorationSnapshotHydrator.HydratedSnapshot hydrated,
            JourneyActionState actions,
            CreditProjection credit,
            ExplorationSafeContext context) {
        return new ExplorationResponse(
                "1.2", snapshot.explorationId(), snapshot.stateVersion(), hydrated.board(),
                List.copyOf(actions.pinnedRefs().stream().map(ref -> (Object) Map.of("type", ref.type(), "id", ref.id())).toList()),
                List.copyOf(actions.excludedRefs().stream().map(ref -> (Object) Map.of("type", ref.type(), "id", ref.id())).toList()), hydrated.unavailableRefs(),
                hydrated.execution(), RunResponse.from(snapshot), NeedStateResponse.from(snapshot, context), credit, null, List.of(), snapshot.updatedAt());
    }

    record NeedStateResponse(List<String> where, List<String> what) {
        static boolean isEligible(ExplorationSnapshot snapshot) {
            var run = snapshot.run();
            return run != null
                    && run.status() == ExplorationRunStatus.COMPLETED
                    && run.outcome() == ExplorationRunOutcome.PROPOSAL
                    && "LLM".equals(run.engine())
                    && run.degradedReason() == null;
        }

        static NeedStateResponse from(ExplorationSnapshot snapshot, ExplorationSafeContext context) {
            if (!isEligible(snapshot) || context == null || context.needState().isEmpty()) {
                return null;
            }
            var where = context.needState().getOrDefault("where", List.of());
            var what = context.needState().getOrDefault("what", List.of());
            if (where.isEmpty() && what.isEmpty()) {
                return null;
            }
            return new NeedStateResponse(List.copyOf(where), List.copyOf(what));
        }
    }

    record RunResponse(
            String schemaVersion,
            UUID runId,
            String status,
            String engine,
            String degradedReason,
            String stage,
            String outcome,
            ClarificationResponse clarification,
            int retryAfterMs,
            Instant createdAt,
            Instant startedAt,
            Instant deadlineAt,
            Object error) {

        static RunResponse from(ExplorationSnapshot snapshot) {
            return from(snapshot.run(), snapshot.board());
        }

        static RunResponse from(ExplorationRun run) {
            return from(run, null);
        }

        private static RunResponse from(ExplorationRun run, PersistedExplorationBoard board) {
            if (run == null) {
                return null;
            }
            boolean completed = run.status() == ExplorationRunStatus.COMPLETED;
            boolean failed = run.status() == ExplorationRunStatus.FAILED;
            boolean completedWithBoard = completed && board != null;
            String engine = completedWithBoard && board.engine() != null ? board.engine() : run.engine();
            String degradedReason = completed || failed
                    ? (completedWithBoard && board.degradedReason() != null
                            ? board.degradedReason()
                            : run.degradedReason())
                    : null;
            int retryAfterMs = (completed || failed) && run.retryAfterMs() > 0L
                    ? (int) Math.min(Integer.MAX_VALUE, run.retryAfterMs())
                    : 0;
            Object error = failed
                    ? Map.of(
                            "code",
                            run.errorCode() != null
                                    ? run.errorCode()
                                    : (degradedReason != null ? degradedReason : "AI_SERVICE_UNAVAILABLE"),
                            "requestId",
                            "run-" + run.id())
                    : null;
            return new RunResponse(
                    "1.2",
                    run.id(),
                    run.status().name(),
                    engine,
                    degradedReason,
                    run.stage(),
                    run.outcome() == null ? null : run.outcome().name(),
                    ClarificationResponse.from(run.clarification()),
                    retryAfterMs,
                    run.createdAt(),
                    run.startedAt(),
                    run.deadlineAt(),
                    error);
        }
    }

    record ClarificationResponse(
            String id,
            String reason,
            String question,
            List<Object> choices,
            boolean allowFreeText) {

        static ClarificationResponse from(ExplorationClarification clarification) {
            if (clarification == null) {
                return null;
            }
            return new ClarificationResponse(
                    clarification.id(),
                    clarification.reason(),
                    clarification.question(),
                    List.of(),
                    clarification.allowFreeText());
        }
    }
}
