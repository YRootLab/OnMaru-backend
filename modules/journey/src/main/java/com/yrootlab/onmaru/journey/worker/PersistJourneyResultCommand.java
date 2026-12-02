package com.yrootlab.onmaru.journey.worker;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PersistJourneyResultCommand(
        UUID runId,
        UUID explorationId,
        int baseVersion,
        JourneyResultEngine engine,
        WorkerDegradedReason degradedReason,
        List<String> orderedRefs,
        String outcome,
        Map<String, String> placeReasons,
        String summaryText,
        String resultReason, com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics,
        com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding,
        Map<String, List<String>> needState) {
    public PersistJourneyResultCommand(UUID runId, UUID explorationId, int baseVersion, JourneyResultEngine engine,
            WorkerDegradedReason degradedReason, List<String> orderedRefs, String outcome, Map<String,String> placeReasons,
            String summaryText, String resultReason, com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics,
            com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding) {
        this(runId, explorationId, baseVersion, engine, degradedReason, orderedRefs, outcome, placeReasons, summaryText,
                resultReason, diagnostics, grounding, Map.of());
    }
    public PersistJourneyResultCommand(UUID runId,UUID explorationId,int baseVersion,JourneyResultEngine engine,WorkerDegradedReason degradedReason,List<String> refs,String outcome,Map<String,String> reasons,String summary,String resultReason,com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics) {
        this(runId,explorationId,baseVersion,engine,degradedReason,refs,outcome,reasons,summary,resultReason,diagnostics,com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported());
    }
    public PersistJourneyResultCommand(UUID runId,UUID explorationId,int baseVersion,JourneyResultEngine engine,
            WorkerDegradedReason degradedReason,List<String> orderedRefs,String outcome,Map<String,String> placeReasons,
            String summaryText,String resultReason) {
        this(runId,explorationId,baseVersion,engine,degradedReason,orderedRefs,outcome,placeReasons,summaryText,resultReason,null);
    }


    public PersistJourneyResultCommand {
        grounding=grounding==null?com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported():grounding;
        orderedRefs = List.copyOf(orderedRefs);
        placeReasons = placeReasons == null ? Map.of() : Map.copyOf(placeReasons);
        needState = needState == null ? Map.of() : Map.copyOf(needState);
    }

    public PersistJourneyResultCommand(
            UUID runId,
            UUID explorationId,
            int baseVersion,
            JourneyResultEngine engine,
            WorkerDegradedReason degradedReason,
            List<String> orderedRefs,
            String outcome,
            Map<String, String> placeReasons,
            String summaryText) {
        this(runId, explorationId, baseVersion, engine, degradedReason, orderedRefs, outcome, placeReasons,
                summaryText, null);
    }

    public PersistJourneyResultCommand(
            UUID runId,
            UUID explorationId,
            int baseVersion,
            JourneyResultEngine engine,
            WorkerDegradedReason degradedReason,
            List<String> orderedRefs,
            String outcome) {
        this(runId, explorationId, baseVersion, engine, degradedReason, orderedRefs, outcome, Map.of(), null, null);
    }
}
