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

    /** Caller-owned transaction variant. The default preserves compatibility for non-JDBC stores. */
    default AdmissionDecision reserve(ConnectionScope connection, AdmissionScope scope, Instant windowStart,
            int limit, int activeLimit, Duration retryAfter, Duration activeRetryAfter,
            java.util.UUID reservationId) {
        throw new UnsupportedOperationException("shared connection admission store not configured");
    }

    boolean settle(java.util.UUID reservationId, boolean refund);

    boolean settleRun(java.util.UUID runId, boolean refund);

    default int refundExpiredReservations() { return 0; }

    void releaseActive(AdmissionScope scope);
}
