package com.yrootlab.onmaru.journey.worker;

import java.util.UUID;

/** Explicit port for V067/V069 intent lease and run creation. */
public interface JourneyIntentConsumer {
    UUID acquireAndCreateRun(UUID intentId, String owner);
    default UUID consumeAndCreateRun(UUID intentId, String owner, java.util.function.Function<java.sql.Connection, UUID> scope) {
        throw new UnsupportedOperationException("shared consumer not configured");
    }
    boolean heartbeat(UUID intentId, String owner);
    boolean fail(UUID intentId, String owner);
}
