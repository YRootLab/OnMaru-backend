package com.yrootlab.onmaru.operations.credit;

import java.util.Optional;
import java.util.UUID;

/** Additive nullable run-to-ledger projection for polling responses. */
public interface JourneyRunCreditProjectionReader {
    Optional<CreditProjection> findByRunId(UUID runId);
}
