package com.yrootlab.onmaru.journey.worker;

import com.yrootlab.onmaru.journey.exploration.ExplorationClarification;
import java.util.List;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ContextTransition;
import java.util.Map;

public record JourneyWorkerPlan(
        List<String> orderedRefs,
        String outcome,
        Map<String, String> placeReasons,
        String summaryText,
        ExplorationClarification clarification,
        String resultReason, com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics,
        com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding,
        Map<String, List<String>> needState, ContextTransition contextTransition) {
    public JourneyWorkerPlan(List<String> refs, String outcome, Map<String,String> reasons, String summary,
            ExplorationClarification clarification, String resultReason,
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics,
            com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding, Map<String,List<String>> needState) {
        this(refs,outcome,reasons,summary,clarification,resultReason,diagnostics,grounding,needState,null);
    }
    public JourneyWorkerPlan withContextTransition(ContextTransition value) {
        return new JourneyWorkerPlan(orderedRefs,outcome,placeReasons,summaryText,clarification,resultReason,diagnostics,grounding,needState,value);
    }
    public JourneyWorkerPlan(List<String> refs,String outcome,Map<String,String> reasons,String summary,ExplorationClarification clarification,String resultReason,com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics,com.yrootlab.onmaru.journey.exploration.GroundingDetails grounding) { this(refs,outcome,reasons,summary,clarification,resultReason,diagnostics,grounding,Map.of()); }
    public JourneyWorkerPlan(List<String> refs,String outcome,Map<String,String> reasons,String summary,ExplorationClarification clarification,String resultReason,com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnostics) {
        this(refs,outcome,reasons,summary,clarification,resultReason,diagnostics,com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported());
    }
    public JourneyWorkerPlan(List<String> orderedRefs, String outcome, Map<String,String> placeReasons,
            String summaryText, ExplorationClarification clarification, String resultReason) {
        this(orderedRefs,outcome,placeReasons,summaryText,clarification,resultReason,null);
    }
    public JourneyWorkerPlan withDiagnostics(com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData data) {
        return new JourneyWorkerPlan(orderedRefs,outcome,placeReasons,summaryText,clarification,resultReason,data,grounding,needState,contextTransition);
    }


    public JourneyWorkerPlan(
            List<String> orderedRefs,
            String outcome,
            Map<String, String> placeReasons,
            String summaryText,
            ExplorationClarification clarification) {
        this(orderedRefs, outcome, placeReasons, summaryText, clarification, null);
    }

    public JourneyWorkerPlan withGrounding(com.yrootlab.onmaru.journey.exploration.GroundingDetails value) {return new JourneyWorkerPlan(orderedRefs,outcome,placeReasons,summaryText,clarification,resultReason,diagnostics,value,needState,contextTransition);}
    public JourneyWorkerPlan withNeedState(Map<String,List<String>> value) {return new JourneyWorkerPlan(orderedRefs,outcome,placeReasons,summaryText,clarification,resultReason,diagnostics,grounding,value,contextTransition);}

    public JourneyWorkerPlan {
        grounding=grounding==null?com.yrootlab.onmaru.journey.exploration.GroundingDetails.notReported():grounding;
        orderedRefs = List.copyOf(orderedRefs);
        placeReasons = placeReasons == null ? Map.of() : Map.copyOf(placeReasons);
        needState = needState == null ? Map.of() : Map.copyOf(needState);
    }

    public JourneyWorkerPlan(List<String> orderedRefs, String outcome) {
        this(orderedRefs, outcome, Map.of(), null, null);
    }

    public JourneyWorkerPlan(
            List<String> orderedRefs,
            String outcome,
            Map<String, String> placeReasons,
            String summaryText) {
        this(orderedRefs, outcome, placeReasons, summaryText, null);
    }

    public static JourneyWorkerPlan clarificationRequired(ExplorationClarification clarification) {
        return new JourneyWorkerPlan(List.of(), "CLARIFICATION_REQUIRED", Map.of(), null, clarification);
    }
}
