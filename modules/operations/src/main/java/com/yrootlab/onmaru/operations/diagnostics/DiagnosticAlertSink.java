package com.yrootlab.onmaru.operations.diagnostics;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Receivers must durably deduplicate alertId; a crash after send can cause redelivery. */
public interface DiagnosticAlertSink {
    void deliver(Alert alert);
    record Alert(UUID alertId,Instant windowStart,DiagnosticAlertPolicy.Rule rule,Map<String,Object> metrics,
            UUID leaseToken,int attempt) { public Alert { metrics=java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(metrics)); } }
}
