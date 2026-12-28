package com.yrootlab.onmaru.testing.performance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Writes bounded, low-cardinality lifecycle evidence when CI profiling is enabled. */
public final class CiLayerEvidence {
    private static final List<Event> EVENTS = new ArrayList<>();
    private static final boolean ENABLED = "true".equals(System.getenv("ONMARU_CI_LAYER_EVENTS"));
    private static final Path OUTPUT = Path.of(System.getenv().getOrDefault(
            "ONMARU_CI_LAYER_OUTPUT", "build/ci-performance"));

    static {
        if (ENABLED) Runtime.getRuntime().addShutdownHook(new Thread(CiLayerEvidence::write, "ci-layer-evidence-writer"));
    }

    private CiLayerEvidence() { }

    public static void measure(String layer, String category, Runnable operation) {
        if (!ENABLED) {
            operation.run();
            return;
        }
        long started = System.nanoTime();
        String outcome = "success";
        try {
            operation.run();
        } catch (RuntimeException | Error failure) {
            outcome = "failed";
            throw failure;
        } finally {
            record(layer, category, (System.nanoTime() - started) / 1_000_000, outcome);
        }
    }

    public static synchronized void record(String layer, String category, long durationMillis, String outcome) {
        if (ENABLED) EVENTS.add(new Event(allowLayer(layer), allowCategory(category), Math.max(0, durationMillis), outcome));
    }

    private static String allowLayer(String value) {
        return switch (value) {
            case "spring_context", "testcontainers", "flyway" -> value;
            default -> "other";
        };
    }

    private static String allowCategory(String value) {
        return switch (value) {
            case "test_context", "postgres", "postgis", "template_migration", "migration_contract" -> value;
            default -> "other";
        };
    }

    private static void write() {
        List<Event> snapshot;
        synchronized (CiLayerEvidence.class) { snapshot = List.copyOf(EVENTS); }
        if (snapshot.isEmpty()) return;
        String json = "{\"schema\":\"onmaru-ci-layer-events/1.0\",\"events\":["
                + snapshot.stream().map(Event::json).collect(java.util.stream.Collectors.joining(",")) + "]}\n";
        try {
            Files.createDirectories(OUTPUT);
            Files.writeString(OUTPUT.resolve("layer-events-" + ProcessHandle.current().pid() + ".json"), json);
        } catch (IOException ignored) {
            // Measurement output must never turn an otherwise valid test result into a failure.
        }
    }

    private record Event(String layer, String category, long durationMs, String outcome) {
        String json() {
            return "{\"layer\":\"" + layer + "\",\"category\":\"" + category
                    + "\",\"duration_ms\":" + durationMs + ",\"outcome\":\"" + outcome + "\"}";
        }
    }
}
