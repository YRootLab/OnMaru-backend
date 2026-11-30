package com.yrootlab.onmaru.journey.diagnostics;
import java.util.Map;
import java.util.UUID;
public interface JourneyDiagnosticSink {
    JourneyDiagnosticSink NOOP = new JourneyDiagnosticSink() { };
    default void safeQuery(UUID runId, String safeQuery, Map<String,Object> versions) { }
    default void summary(UUID runId, JourneyDiagnosticData data) { }
}
