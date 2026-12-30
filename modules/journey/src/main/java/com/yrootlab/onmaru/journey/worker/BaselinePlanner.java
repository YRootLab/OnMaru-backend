package com.yrootlab.onmaru.journey.worker;

@FunctionalInterface
public interface BaselinePlanner {

    JourneyWorkerPlan plan(CandidatePayload payload);

    default JourneyWorkerPlan plan(CandidatePayload payload, String query) {
        return plan(payload);
    }
}
