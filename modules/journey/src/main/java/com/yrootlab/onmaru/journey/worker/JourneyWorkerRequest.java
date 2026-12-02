package com.yrootlab.onmaru.journey.worker;

import java.time.Instant;
import java.util.UUID;

public record JourneyWorkerRequest(
        UUID runId,
        UUID explorationId,
        String actorKey,
        int expectedGeneration,
        String datasetRevision,
        String regionCode,
        String queryText,
        int baseVersion,
        String requestId,
        String traceId,
        Instant deadlineAt,
        String intentToken) {

    /** Compatibility constructor for pre-V067 callers and fixtures. */
    public JourneyWorkerRequest(
            UUID runId,
            UUID explorationId,
            String actorKey,
            int expectedGeneration,
            String datasetRevision,
            String regionCode,
            String queryText,
            int baseVersion,
            String requestId,
            String traceId,
            Instant deadlineAt) {
        this(runId, explorationId, actorKey, expectedGeneration, datasetRevision, regionCode,
                queryText, baseVersion, requestId, traceId, deadlineAt, null);
    }
}
