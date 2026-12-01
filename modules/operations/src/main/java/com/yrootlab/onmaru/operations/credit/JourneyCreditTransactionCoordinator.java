package com.yrootlab.onmaru.operations.credit;

import java.util.UUID;
import com.yrootlab.onmaru.operations.transaction.ConnectionScope;

/**
 * Additive transaction boundary for admission + monthly credit + enqueue intent.
 * Implementations must execute all steps on one JDBC connection and roll back as a unit.
 */
public interface JourneyCreditTransactionCoordinator {
    AdmissionCreditReservation reserveAndLink(String memberId, String requestId, String idempotencyKey,
                                               UUID admissionReservationId);

    /** Shared-connection seam; caller owns transaction begin/commit/rollback. */
    default AdmissionCreditReservation reserveAndLink(ConnectionScope scope, String memberId, String requestId,
                                                       String idempotencyKey, UUID admissionReservationId) {
        throw new UnsupportedOperationException("shared connection coordinator not configured");
    }

    default AdmissionCreditReservation reserveAndLinkAndEnqueue(ConnectionScope scope, String memberId,
            String requestId, String idempotencyKey, UUID admissionReservationId, RunCreationPayload payload) {
        throw new UnsupportedOperationException("queue-intent coordinator not configured");
    }

    void release(AdmissionCreditReservation reservation);

    void commit(AdmissionCreditReservation reservation, boolean assistantResponseReturned);

    record AdmissionCreditReservation(UUID admissionReservationId, UUID monthlyLedgerId,
                                      String memberId, String requestId) {}

    record RunCreationPayload(UUID explorationId, String actorKey, int baseVersion,
                              java.time.Instant createdAt, java.time.Instant deadlineAt,
                              int generation, String engine, String requestHash) {}
}
