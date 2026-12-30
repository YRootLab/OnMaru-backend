package com.yrootlab.onmaru.worker.journey;

import com.yrootlab.onmaru.journey.exploration.ExplorationActor;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerRequest;
import com.yrootlab.onmaru.operations.admission.*;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import com.yrootlab.onmaru.web.exploration.JourneyAiAdmissionPolicyResolver;
import com.yrootlab.onmaru.web.exploration.JourneyAiTestQuotaProperties;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkspaceCreditTests {
    @Test void onlyConfiguredMembersAreExempt() {
        var id = UUID.randomUUID();
        var policy = new AdmissionPolicy(Duration.ofDays(1), List.of(
                new OperationBudget("journey.ai", SubjectType.MEMBER, 5, Duration.ofDays(1), 1)));
        var resolver = new JourneyAiAdmissionPolicyResolver(policy, new JourneyAiTestQuotaProperties(), id.toString()::equals);
        var now = Instant.parse("2026-12-30T00:00:00Z");
        var budget = resolver.resolve(ExplorationActor.member(id), now).budgets().getFirst();
        assertEquals(Integer.MAX_VALUE, budget.limit());
        assertEquals(1, budget.activeLimit());
        assertSame(policy, resolver.resolve(ExplorationActor.guest(id.toString()), now));
        assertSame(policy, resolver.resolve(ExplorationActor.member(UUID.randomUUID()), now));

        var ledger = mock(MonthlyCreditLedger.class);
        var port = new JdbcCreditSettlementPort(ledger, null, id.toString()::equals);
        var request = mock(JourneyWorkerRequest.class);
        when(request.requestId()).thenReturn("req");
        when(request.actorKey()).thenReturn("MEMBER:" + id);
        port.settle(request, "success", true);
        verify(ledger).settleByRequest(id.toString(), "req", false);
        when(request.actorKey()).thenReturn("MEMBER:ordinary");
        port.settle(request, "success", true);
        verify(ledger).settleByRequest("ordinary", "req", true);
    }
}
