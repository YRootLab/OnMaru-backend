package com.yrootlab.onmaru.journey.exploration;

import java.util.List;
import java.util.Map;

public record PersistedExplorationBoard(
        String engine,
        String degradedReason,
        String outcome,
        List<String> orderedRefs,
        Map<String, String> placeReasons,
        String summaryText,
        GroundingDetails grounding) {
    public PersistedExplorationBoard(String engine,String degradedReason,String outcome,List<String> refs,Map<String,String> reasons,String summary) {this(engine,degradedReason,outcome,refs,reasons,summary,GroundingDetails.notReported());}

    public PersistedExplorationBoard {
        grounding=grounding==null?GroundingDetails.notReported():grounding;
        orderedRefs = orderedRefs == null ? List.of() : List.copyOf(orderedRefs);
        placeReasons = placeReasons == null ? Map.of() : Map.copyOf(placeReasons);
    }
}
