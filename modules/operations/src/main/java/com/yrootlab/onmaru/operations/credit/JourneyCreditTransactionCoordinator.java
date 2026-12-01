package com.yrootlab.onmaru.operations.credit;

import java.util.UUID;

/**
 * Additive transaction boundary for admission + monthly credit + enqueue intent.
 * Implementations must execute all steps on one JDBC connection and roll back as a unit.
 */
public interface JourneyCreditTransactionCoordinator {
    AdmissionCreditReservation reserveAndLink(String memberId, String requestId, String idempotencyKey,
                                               UUID admissionReservationId);

    void release(AdmissionCreditReservation reservation);

    void commit(AdmissionCreditReservation reservation, boolean assistantResponseReturned);

    record AdmissionCreditReservation(UUID admissionReservationId, UUID monthlyLedgerId,
                                      String memberId, String requestId) {}
}
