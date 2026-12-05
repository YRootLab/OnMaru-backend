package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.ObjectProvider;

/** Read-only monthly balance endpoint; charging remains owned by the execution boundary. */
@RestController
public final class JourneyCreditController {
    private static final String SESSION_COOKIE = "__Host-onmaru-session";
    private final ExplorationActorResolver actors;
    private final ObjectProvider<MonthlyCreditLedger> ledger;

    JourneyCreditController(ExplorationActorResolver actors, ObjectProvider<MonthlyCreditLedger> ledger) {
        this.actors = actors; this.ledger = ledger;
    }

    @GetMapping("/api/v1/me/journey-credits")
    ResponseEntity<BalanceResponse> balance(@CookieValue(name = SESSION_COOKIE, required = false) String sessionToken,
                                             @CookieValue(name = ExplorationActorResolver.GUEST_COOKIE, required = false) String guestToken) {
        var actor = actors.resolve(sessionToken, guestToken).actor();
        var implementation = ledger.getIfAvailable();
        if (implementation == null) return ResponseEntity.status(503).build();
        if (actor.type() != com.yrootlab.onmaru.journey.exploration.ExplorationActorType.MEMBER) {
            return ResponseEntity.status(401).build();
        }
        var balance = implementation.balance(actor.subject());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new BalanceResponse(
                balance.period().toString(), MonthlyCreditLedger.MONTHLY_LIMIT,
                MonthlyCreditLedger.MONTHLY_LIMIT - balance.remainingMonthlyCredits(),
                balance.remainingMonthlyCredits(), balance.nextResetDate().toString()));
    }

    public record BalanceResponse(String period, int monthlyLimit, int usedMonthlyCredits,
                                  int remainingMonthlyCredits, String nextResetDate) {}
}
