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
    private final ObjectProvider<com.yrootlab.onmaru.operations.admission.AdmissionService> admission;
    private final ObjectProvider<JourneyAiAdmissionPolicyResolver> policies;
    private final java.time.Clock clock;

    JourneyCreditController(ExplorationActorResolver actors, ObjectProvider<MonthlyCreditLedger> ledger,
                            ObjectProvider<com.yrootlab.onmaru.operations.admission.AdmissionService> admission,
                            ObjectProvider<JourneyAiAdmissionPolicyResolver> policies,
                            ObjectProvider<java.time.Clock> clock) {
        this.actors = actors; this.ledger = ledger; this.admission = admission; this.policies = policies;
        this.clock = clock.getIfAvailable(java.time.Clock::systemUTC);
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
        var daily = dailyUsage(actor);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new BalanceResponse(
                balance.period().toString(), MonthlyCreditLedger.MONTHLY_LIMIT,
                MonthlyCreditLedger.MONTHLY_LIMIT - balance.remainingMonthlyCredits(),
                balance.remainingMonthlyCredits(), balance.nextResetDate().toString(),
                daily == null ? null : daily.limit() >= Integer.MAX_VALUE / 2 ? null : daily.limit(),
                daily == null || daily.limit() >= Integer.MAX_VALUE / 2 ? null : daily.remaining(),
                daily == null ? null : daily.resetsAt().toString(), policies.getIfAvailable() != null && policies.getObject().unlimited(actor)));
    }

    /** Same journey.ai budget the run path consumes; read-only, so a display failure never blocks the balance. */
    private com.yrootlab.onmaru.operations.admission.AdmissionService.AdmissionUsage dailyUsage(
            com.yrootlab.onmaru.journey.exploration.ExplorationActor actor) {
        var service = admission.getIfAvailable();
        var resolver = policies.getIfAvailable();
        if (service == null || resolver == null) return null;
        try {
            return service.usage(new com.yrootlab.onmaru.operations.admission.AdmissionRequest("journey.ai",
                    new com.yrootlab.onmaru.operations.admission.AdmissionSubject(
                            com.yrootlab.onmaru.operations.admission.SubjectType.MEMBER, actor.subject())),
                    resolver.resolve(actor, clock.instant()));
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public record BalanceResponse(String period, int monthlyLimit, int usedMonthlyCredits,
                                  int remainingMonthlyCredits, String nextResetDate,
                                  Integer dailyLimit, Integer remainingDailyCredits, String dailyResetAt, boolean unlimited) {}
}
