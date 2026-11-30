package com.yrootlab.onmaru.journey.diagnostics;
import java.util.Map;
import java.util.UUID;
public interface JourneyDiagnosticSink {
    JourneyDiagnosticSink NOOP = new JourneyDiagnosticSink() { };
    /** Only diagnostic writes belong here; never wrap privacy, ownership or result operations. */
    static void bestEffort(String stage, Runnable write) {
        try { write.run(); }
        catch (RuntimeException failure) { reportFailure(stage); }
    }
    static void reportFailure(String stage) {
        // Fixed stage names only; no exception, query, actor or execution identifiers.
        System.getLogger("journey_turn_diagnostics").log(System.Logger.Level.WARNING,
                "journey_turn_diagnostics write_failed stage=" + stage);
    }
    default void safeQuery(UUID runId, String safeQuery, Map<String,Object> versions) { }
    default void summary(UUID runId, JourneyDiagnosticData data) { }
}
