package com.yrootlab.onmaru.journey.exploration;

import com.yrootlab.onmaru.journey.actions.ResourceRef;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ExplorationState(
        UUID id,
        ExplorationActor owner,
        int stateVersion,
        String regionCode,
        ExplorationRun latestRun,
        Instant updatedAt,
        PersistedExplorationBoard board,
        List<ResourceRef> pinnedRefs,
        List<ResourceRef> excludedRefs,
        java.util.Map<String, List<String>> needState,
        List<String> shownPlaceIds) {

    public ExplorationState {
        pinnedRefs = pinnedRefs == null ? List.of() : List.copyOf(pinnedRefs);
        excludedRefs = excludedRefs == null ? List.of() : List.copyOf(excludedRefs);
        needState = needState == null ? java.util.Map.of() : java.util.Map.copyOf(needState);
        shownPlaceIds = shownPlaceIds == null ? List.of() : List.copyOf(shownPlaceIds);
    }

    public ExplorationState(
            UUID id,
            ExplorationActor owner,
            int stateVersion,
            String regionCode,
            ExplorationRun latestRun,
            Instant updatedAt) {
        this(id, owner, stateVersion, regionCode, latestRun, updatedAt, null, List.of(), List.of(), java.util.Map.of(), List.of());
    }

    public ExplorationState(
            UUID id,
            ExplorationActor owner,
            int stateVersion,
            String regionCode,
            ExplorationRun latestRun,
            Instant updatedAt,
            PersistedExplorationBoard board) {
        this(id, owner, stateVersion, regionCode, latestRun, updatedAt, board, List.of(), List.of(), java.util.Map.of(), List.of());
    }
    public ExplorationState(UUID id, ExplorationActor owner, int stateVersion, String regionCode, ExplorationRun latestRun,
                            Instant updatedAt, PersistedExplorationBoard board, List<ResourceRef> pinnedRefs,
                            List<ResourceRef> excludedRefs) {
        this(id, owner, stateVersion, regionCode, latestRun, updatedAt, board, pinnedRefs, excludedRefs, java.util.Map.of(), List.of());
    }

    ExplorationSnapshot snapshot() {
        return new ExplorationSnapshot(id, stateVersion, regionCode, latestRun, updatedAt, board);
    }
}
