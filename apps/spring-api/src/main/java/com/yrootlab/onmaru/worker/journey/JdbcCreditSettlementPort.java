package com.yrootlab.onmaru.worker.journey;

import com.yrootlab.onmaru.journey.worker.CreditSettlementPort;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerRequest;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;

/** Spring adapter; worker only sees the journey port and request token. */
public final class JdbcCreditSettlementPort implements CreditSettlementPort {
    private final MonthlyCreditLedger ledger;
    public JdbcCreditSettlementPort(MonthlyCreditLedger ledger) { this.ledger = ledger; }
    @Override public void settle(JourneyWorkerRequest request, String outcome, boolean assistantResponseReturned) {
        var actor = request.actorKey();
        if (actor == null || request.requestId() == null) return;
        int colon = actor.indexOf(':');
        // actorKey is "MEMBER:<id>"; guests never reserve credits.
        if (colon > 0 && !"MEMBER".equalsIgnoreCase(actor.substring(0, colon))) return;
        var member = colon > 0 ? actor.substring(colon + 1) : actor;
        try {
            ledger.settleByRequest(member, request.requestId(), assistantResponseReturned);
        } catch (RuntimeException exception) {
            // Settlement must never fail an already-finished run.
            org.slf4j.LoggerFactory.getLogger(JdbcCreditSettlementPort.class)
                    .warn("journey credit settlement skipped: {}", exception.getMessage());
        }
    }
}
