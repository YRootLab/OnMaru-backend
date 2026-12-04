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
        var member = actor.startsWith("member:") ? actor.substring("member:".length()) : actor;
        ledger.settleByRequest(member, request.requestId(), assistantResponseReturned);
    }
}
