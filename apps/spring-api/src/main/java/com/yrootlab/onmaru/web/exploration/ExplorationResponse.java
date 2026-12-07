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
import com.yrootlab.onmaru.journey.exploration.GroundingDetails;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

record ExplorationResponse(
        String schemaVersion,
        UUID explorationId,
        int stateVersion,
        @Schema(implementation = JourneyBoardSchema.class) Object board,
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
                "1.3",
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
                "1.3", snapshot.explorationId(), snapshot.stateVersion(), hydrated.board(),
                List.copyOf(actions.pinnedRefs().stream().map(ref -> (Object) Map.of("type", ref.type(), "id", ref.id())).toList()),
                List.copyOf(actions.excludedRefs().stream().map(ref -> (Object) Map.of("type", ref.type(), "id", ref.id())).toList()), hydrated.unavailableRefs(),
                hydrated.execution(), RunResponse.from(snapshot), NeedStateResponse.from(snapshot, context), credit, null, List.of(), snapshot.updatedAt());
    }

    record NeedStateResponse(
            @ArraySchema(maxItems = 10, schema = @Schema(maxLength = 120)) List<String> where,
            @ArraySchema(maxItems = 10, schema = @Schema(maxLength = 120)) List<String> what) {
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

    @Schema(name = "JourneyBoard")
    record JourneyBoardSchema(
            @Schema(implementation = GroundingDetails.class) GroundingDetails grounding,
            String title,
            String querySummary,
            BoardRefSchema regionRef,
            List<BoardCandidateSchema> candidates,
            List<BoardLegSchema> legs,
            List<BoardResourceSchema> resources,
            List<BoardRelationSchema> relations,
            List<BoardEvidenceSchema> evidence) { }

    @Schema(name = "ResourceRef")
    record BoardRefSchema(String type, String id) { }

    @Schema(name = "JourneyCandidate")
    record BoardCandidateSchema(
            BoardRefSchema placeRef,
            String reason,
            List<String> evidenceRefs,
            List<String> relationRefs,
            List<BoardConstraintCheckSchema> constraintChecks) { }

    @Schema(name = "ConstraintCheck")
    record BoardConstraintCheckSchema(String key, String status, String label, List<String> evidenceRefs) { }

    @Schema(name = "JourneyLeg")
    record BoardLegSchema(
            BoardRefSchema fromRef,
            BoardRefSchema toRef,
            int order,
            Integer distanceMeters,
            String distanceKind,
            String distanceBand) { }

    @Schema(name = "ImageAsset")
    record BoardImageSchema(String url, String alt, String sourceName) { }

    @Schema(name = "GeoPoint")
    record BoardGeoPointSchema(double latitude, double longitude, String accuracy) { }

    @Schema(name = "JourneyResource")
    record BoardResourceSchema(
            BoardRefSchema ref,
            String title,
            String category,
            String description,
            BoardRefSchema regionRef,
            String summary,
            String address,
            BoardImageSchema image,
            List<BoardImageSchema> images,
            BoardGeoPointSchema location,
            List<String> sourceRefs,
            List<String> unavailableFields) { }

    @Schema(name = "Relation")
    record BoardRelationSchema(
            String id,
            BoardRefSchema sourceRef,
            BoardRefSchema targetRef,
            String type,
            String label,
            List<String> evidenceRefs) { }

    @Schema(name = "Evidence")
    record BoardEvidenceSchema(
            String id,
            String kind,
            String sourceName,
            String sourceUrl,
            String sourceRevision,
            String summary,
            Instant asOf) { }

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
            Object error,
            @Schema(nullable = true, description = "활성 run의 현재 origin 상대 SSE URL. 종료 상태는 null")
            String eventsUrl) {

        static RunResponse from(ExplorationSnapshot snapshot) {
            return from(snapshot.explorationId(), snapshot.run(), snapshot.board());
        }

        static RunResponse from(UUID explorationId, ExplorationRun run) {
            return from(explorationId, run, null);
        }

        private static RunResponse from(UUID explorationId, ExplorationRun run, PersistedExplorationBoard board) {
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
                    "1.3",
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
                    error,
                    run.status() == ExplorationRunStatus.QUEUED || run.status() == ExplorationRunStatus.RUNNING
                            ? "/api/v1/explorations/" + explorationId + "/runs/" + run.id() + "/events"
                            : null);
        }
    }

    record ClarificationResponse(
            String id,
            @Schema(allowableValues = {"REGION_MISSING", "REGION_AMBIGUOUS", "UNSUPPORTED_CONDITION", "AMBIGUOUS_TARGET", "CONFLICTING_CONDITIONS", "UNSUPPORTED_SCOPE", "SEMANTIC_LOSS"})
            String reason,
            String question,
            @ArraySchema(maxItems = 5, schema = @Schema(implementation = ClarificationChoiceResponse.class))
            List<ClarificationChoiceResponse> choices,
            boolean allowFreeText,
            @Schema(minLength = 1)
            String slot,
            @Schema(maxLength = 500)
            String preface,
            @ArraySchema(maxItems = 5, schema = @Schema(implementation = ClarificationOptionResponse.class))
            List<ClarificationOptionResponse> options,
            boolean allowSkip,
            @Schema(minimum = "1")
            int round,
            @Schema(minimum = "2", maximum = "5")
            int maxRounds) {

        static ClarificationResponse from(ExplorationClarification clarification) {
            if (clarification == null) {
                return null;
            }
            return new ClarificationResponse(
                    clarification.id(),
                    clarification.reason(),
                    clarification.question(),
                    List.of(),
                    clarification.allowFreeText(),
                    clarification.slot(),
                    clarification.preface(),
                    clarification.options().stream()
                            .map(option -> new ClarificationOptionResponse(option.id(), option.label()))
                            .toList(),
                    clarification.allowSkip(),
                    clarification.round(),
                    clarification.maxRounds());
        }
    }

    @Schema(name = "ClarificationOption")
    record ClarificationOptionResponse(
            @Schema(minLength = 1, maxLength = 80) String id,
            @Schema(minLength = 1, maxLength = 100) String label) { }

    @Schema(name = "ClarificationChoice")
    record ClarificationChoiceResponse(
            @Schema(minLength = 1, maxLength = 80) String id,
            @Schema(minLength = 1, maxLength = 100) String label,
            @Schema(maxLength = 32) String regionCode) { }
}
