package com.yrootlab.onmaru.journey.worker;

/** Outbound seam for BE-owned credit settlement; journey never depends on persistence adapters. */
public interface CreditSettlementPort {
    CreditSettlementPort NOOP = (request, outcome, assistantResponse) -> {};
    void settle(JourneyWorkerRequest request, String outcome, boolean assistantResponseReturned);
}
