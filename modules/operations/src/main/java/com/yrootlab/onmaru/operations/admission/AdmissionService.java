package com.yrootlab.onmaru.operations.admission;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;

public final class AdmissionService {

    private static final Duration DAILY_WINDOW = Duration.ofDays(1);
    private static final Duration ACTIVE_RETRY_AFTER = Duration.ofSeconds(30);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final AdmissionStore store;
    private final Clock clock;
    private final AdmissionObservationSink observationSink;

    public AdmissionService(AdmissionStore store, Clock clock) {
        this(store, clock, AdmissionObservationSink.NOOP);
    }

    public AdmissionService(AdmissionStore store, Clock clock, AdmissionObservationSink observationSink) {
        this.store = store;
        this.clock = clock;
        this.observationSink = observationSink == null ? AdmissionObservationSink.NOOP : observationSink;
    }

    public AdmissionDecision admit(AdmissionRequest request, AdmissionPolicy policy) {
        var budget = policy.budgetFor(request.operation(), request.subject().type());
        var window = budget.window() == null ? policy.window() : budget.window();
        var now = clock.instant();
        var windowStart = windowStart(now, window, budget.windowAnchor());
        var retryAfter = Duration.between(now, windowStart.plus(window));
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        var decision = store.tryConsume(scope, windowStart, budget.limit(), retryAfter);
        observationSink.recordDecision(scope, decision);
        return decision;
    }

    public AdmissionDecision admitActive(AdmissionRequest request, AdmissionPolicy policy) {
        var budget = policy.budgetFor(request.operation(), request.subject().type());
        if (budget.activeLimit() <= 0) {
            return admit(request, policy);
        }
        var window = budget.window() == null ? policy.window() : budget.window();
        var now = clock.instant();
        var windowStart = windowStart(now, window, budget.windowAnchor());
        var retryAfter = Duration.between(now, windowStart.plus(window));
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        var decision = store.tryStart(scope, windowStart, budget.limit(), budget.activeLimit(), retryAfter, ACTIVE_RETRY_AFTER);
        observationSink.recordDecision(scope, decision);
        return decision;
    }

    public AdmissionDecision reserve(AdmissionRequest request, AdmissionPolicy policy, java.util.UUID reservationId) {
        java.util.Objects.requireNonNull(reservationId, "reservationId");
        var budget = policy.budgetFor(request.operation(), request.subject().type());
        var window = budget.window() == null ? policy.window() : budget.window();
        var now = clock.instant();
        var start = windowStart(now, window, budget.windowAnchor());
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        var decision = store.reserve(scope, start, budget.limit(), budget.activeLimit(),
                Duration.between(now, start.plus(window)), ACTIVE_RETRY_AFTER, reservationId);
        observationSink.recordDecision(scope, decision);
        return decision;
    }

    public AdmissionDecision reserve(ConnectionScope connection, AdmissionRequest request, AdmissionPolicy policy,
                                     java.util.UUID reservationId) {
        java.util.Objects.requireNonNull(connection, "connection");
        java.util.Objects.requireNonNull(reservationId, "reservationId");
        var budget = policy.budgetFor(request.operation(), request.subject().type());
        var window = budget.window() == null ? policy.window() : budget.window();
        var now = clock.instant();
        var start = windowStart(now, window, budget.windowAnchor());
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        var decision = store.reserve(connection, scope, start, budget.limit(), budget.activeLimit(),
                Duration.between(now, start.plus(window)), ACTIVE_RETRY_AFTER, reservationId);
        observationSink.recordDecision(scope, decision);
        return decision;
    }

    public boolean settle(java.util.UUID reservationId, boolean refund) {
        return store.settle(reservationId, refund);
    }

    public boolean settleRun(java.util.UUID runId, boolean refund) {
        return store.settleRun(runId, refund);
    }

    public boolean settleRun(java.util.UUID runId, boolean refund, AdmissionRequest request) {
        var settled = store.settleRun(runId, refund);
        if (settled) {
            observationSink.recordRelease(new AdmissionScope(request.operation(), request.subject().type(), request.subject().key()));
        }
        return settled;
    }

    /** Read-only view of a budget for display; never consumes. */
    public AdmissionUsage usage(AdmissionRequest request, AdmissionPolicy policy) {
        var budget = policy.budgetFor(request.operation(), request.subject().type());
        var window = budget.window() == null ? policy.window() : budget.window();
        var now = clock.instant();
        var windowStart = windowStart(now, window, budget.windowAnchor());
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        int used = Math.max(0, store.consumed(scope, windowStart));
        return new AdmissionUsage(budget.limit(), Math.max(0, budget.limit() - used), windowStart.plus(window));
    }

    public record AdmissionUsage(int limit, int remaining, Instant resetsAt) {}

    public int refundExpiredReservations() { return store.refundExpiredReservations(); }

    public void releaseActive(AdmissionRequest request, AdmissionPolicy policy) {
        policy.budgetFor(request.operation(), request.subject().type());
        var scope = new AdmissionScope(request.operation(), request.subject().type(), request.subject().key());
        store.releaseActive(scope);
        observationSink.recordRelease(scope);
    }

    private Instant windowStart(Instant now, Duration window, Instant anchor) {
        if (anchor != null) {
            if (now.isBefore(anchor)) {
                throw new IllegalArgumentException("now must not precede windowAnchor");
            }
            long elapsedWindows = Duration.between(anchor, now).dividedBy(window);
            return anchor.plus(window.multipliedBy(elapsedWindows));
        }
        if (DAILY_WINDOW.equals(window)) {
            return now.atZone(KST).toLocalDate().atStartOfDay(KST).toInstant();
        }
        long windowSeconds = window.toSeconds();
        long epochSecond = now.getEpochSecond();
        return Instant.ofEpochSecond(epochSecond - Math.floorMod(epochSecond, windowSeconds));
    }
}
