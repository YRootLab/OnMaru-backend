package com.yrootlab.onmaru.operations.admission;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public final class InMemoryAdmissionStore implements AdmissionStore {

    private final Map<AdmissionScope, AdmissionCounter> counters = new HashMap<>();

    @Override
    public synchronized AdmissionDecision tryConsume(
            AdmissionScope scope,
            Instant windowStart,
            int limit,
            Duration retryAfter
    ) {
        var counter = counters.get(scope);
        if (counter == null || !counter.windowStart().equals(windowStart)) {
            counters.put(scope, new AdmissionCounter(windowStart, 1, counter == null ? 0 : counter.activeCount()));
            return AdmissionDecision.allow();
        }
        if (counter.consumed() >= limit) {
            return AdmissionDecision.rejected(retryAfter);
        }
        counters.put(scope, new AdmissionCounter(windowStart, counter.consumed() + 1, counter.activeCount()));
        return AdmissionDecision.allow();
    }

    @Override
    public synchronized AdmissionDecision tryStart(
            AdmissionScope scope,
            Instant windowStart,
            int limit,
            int activeLimit,
            Duration retryAfter,
            Duration activeRetryAfter
    ) {
        var counter = counters.get(scope);
        if (counter == null || !counter.windowStart().equals(windowStart)) {
            counter = new AdmissionCounter(windowStart, 0, counter == null ? 0 : counter.activeCount());
            counters.put(scope, counter);
        }
        if (counter.consumed() >= limit) {
            return AdmissionDecision.rejected(retryAfter);
        }
        if (counter.activeCount() >= activeLimit) {
            return AdmissionDecision.rejected(activeRetryAfter, AdmissionRejectionReason.ACTIVE_LIMIT);
        }
        counters.put(scope, new AdmissionCounter(
                windowStart,
                counter.consumed() + 1,
                counter.activeCount() + 1));
        return AdmissionDecision.allow();
    }

    private final Map<java.util.UUID, Reservation> reservations = new HashMap<>();
    private record Reservation(AdmissionScope scope, Instant window, boolean active, java.util.UUID runId, boolean settled) { }

    @Override
    public synchronized AdmissionDecision reserve(AdmissionScope scope, Instant windowStart, int limit, int activeLimit,
            Duration retryAfter, Duration activeRetryAfter, java.util.UUID id) {
        if (reservations.containsKey(id)) throw new IllegalArgumentException("duplicate reservation");
        var decision = activeLimit > 0
                ? tryStart(scope, windowStart, limit, activeLimit, retryAfter, activeRetryAfter)
                : tryConsume(scope, windowStart, limit, retryAfter);
        if (decision.allowed()) reservations.put(id, new Reservation(scope, windowStart, activeLimit > 0, id, false));
        return decision;
    }

    @Override
    public synchronized boolean settle(java.util.UUID id, boolean refund) {
        var r = reservations.get(id);
        if (r == null || r.settled()) return false;
        var c = counters.get(r.scope());
        counters.put(r.scope(), new AdmissionCounter(c.windowStart(),
                refund && c.windowStart().equals(r.window()) ? Math.max(0, c.consumed() - 1) : c.consumed(),
                r.active() ? Math.max(0, c.activeCount() - 1) : c.activeCount()));
        reservations.put(id, new Reservation(r.scope(), r.window(), r.active(), r.runId(), true));
        return true;
    }

    @Override
    public synchronized boolean settleRun(java.util.UUID runId, boolean refund) {
        return reservations.entrySet().stream().filter(e -> runId.equals(e.getValue().runId()))
                .findFirst().map(e -> settle(e.getKey(), refund)).orElse(false);
    }

    @Override
    public synchronized void releaseActive(AdmissionScope scope) {
        var counter = counters.get(scope);
        if (counter == null || counter.activeCount() == 0) {
            return;
        }
        counters.put(scope, new AdmissionCounter(
                counter.windowStart(),
                counter.consumed(),
                counter.activeCount() - 1));
    }

    @Override
    public synchronized int consumed(AdmissionScope scope, Instant windowStart) {
        var counter = counters.get(scope);
        return counter != null && counter.windowStart().equals(windowStart) ? counter.consumed() : 0;
    }
}
