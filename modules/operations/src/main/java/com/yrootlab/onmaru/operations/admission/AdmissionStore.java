package com.yrootlab.onmaru.operations.admission;

import java.time.Duration;
import java.time.Instant;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;

public interface AdmissionStore {
    AdmissionDecision tryConsume(AdmissionScope scope, Instant windowStart, int limit, Duration retryAfter);

    AdmissionDecision tryStart(
            AdmissionScope scope,
            Instant windowStart,
            int limit,
            int activeLimit,
            Duration retryAfter,
            Duration activeRetryAfter);

    AdmissionDecision reserve(AdmissionScope scope, Instant windowStart, int limit, int activeLimit,
            Duration retryAfter, Duration activeRetryAfter, java.util.UUID reservationId);

    /** Caller-owned transaction variant. Non-transactional stores retain their compatibility behavior. */
    default AdmissionDecision reserve(ConnectionScope connection, AdmissionScope scope, Instant windowStart,
            int limit, int activeLimit, Duration retryAfter, Duration activeRetryAfter,
            java.util.UUID reservationId) {
        return reserve(scope, windowStart, limit, activeLimit, retryAfter, activeRetryAfter, reservationId);
    }

    /** Read-only: units already consumed in the window. Stores without a counter report 0. */
    default int consumed(AdmissionScope scope, Instant windowStart) {
        return 0;
    }

    boolean settle(java.util.UUID reservationId, boolean refund);

    boolean settleRun(java.util.UUID runId, boolean refund);

    default int refundExpiredReservations() { return 0; }

    void releaseActive(AdmissionScope scope);
}
