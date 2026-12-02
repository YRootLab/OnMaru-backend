package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.journey.exploration.*;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator.RunCreationPayload;
import com.yrootlab.onmaru.operations.transaction.TransactionCoordinator;
import com.yrootlab.onmaru.operations.admission.*;
import com.yrootlab.onmaru.web.exploration.JourneyAiAdmissionPolicyResolver;
import java.time.Duration;
import java.util.UUID;

/** Shared application transaction boundary for create and createTurn. */
final class ExplorationCreateFacade {
    private final ExplorationService service;
    private final TransactionCoordinator transactions;
    private final JourneyCreditTransactionCoordinator credits;
    private final AdmissionService admission;
    private final JourneyAiAdmissionPolicyResolver policyResolver;
    private final java.time.Clock clock;
    ExplorationCreateFacade(ExplorationService service, TransactionCoordinator transactions,
                             JourneyCreditTransactionCoordinator credits, AdmissionService admission,
                             JourneyAiAdmissionPolicyResolver policyResolver, java.time.Clock clock) {
        this.service = service; this.transactions = transactions; this.credits = credits;
        this.admission = admission; this.policyResolver = policyResolver; this.clock = clock;
    }
    ExplorationSnapshot create(ExplorationActor actor, CreateExplorationCommand command,
                               String requestId, String key, UUID admissionId) {
        try { return transactions.inTransaction(scope -> {
            var reservation = reserveIfNeeded(scope, actor, service.willCreateAiRun(actor, command), admissionId);
            var context = new com.yrootlab.onmaru.journey.worker.JourneyTransactionContext() {
                public <T> T execute(java.util.function.Function<java.sql.Connection, T> work) { return scope.execute(work); }
                public void afterCommit(Runnable callback) { scope.afterCommit(callback); }
            };
            var result = service.create(context, actor, command,
                    reservation == null ? UUID.randomUUID() : reservation);
            link(scope, actor, result, requestId, key, reservation);
            return result;
        }); } catch (RuntimeException failure) { throw failure; }
    }
    ExplorationSnapshot createTurn(ExplorationActor actor, UUID explorationId,
                                   CreateExplorationTurnCommand command,
                                   String requestId, String key, UUID admissionId) {
        try { return transactions.inTransaction(scope -> {
            var reservation = reserveIfNeeded(scope, actor, service.willCreateTurnAiRun(actor, explorationId, command), admissionId);
            var context = new com.yrootlab.onmaru.journey.worker.JourneyTransactionContext() {
                public <T> T execute(java.util.function.Function<java.sql.Connection, T> work) { return scope.execute(work); }
                public void afterCommit(Runnable callback) { scope.afterCommit(callback); }
            };
            var result = service.createTurn(context, actor, explorationId, command,
                    reservation == null ? UUID.randomUUID() : reservation);
            link(scope, actor, result, requestId, key, reservation);
            return result;
        }); } catch (RuntimeException failure) { throw failure; }
    }
    private UUID reserveIfNeeded(com.yrootlab.onmaru.operations.transaction.ConnectionScope scope,
                                 ExplorationActor actor, boolean needed, UUID ignored) {
        if (!needed) return null;
        if (actor.type() == ExplorationActorType.GUEST) throw new ExplorationAuthenticationRequiredException();
        var id = UUID.randomUUID();
        var decision = admission.reserve(scope, new AdmissionRequest("journey.ai",
                new AdmissionSubject(actor.type() == ExplorationActorType.MEMBER ? SubjectType.MEMBER : SubjectType.GUEST, actor.subject())),
                policyResolver.resolve(actor, clock.instant()), id);
        if (!decision.allowed()) throw new ExplorationQuotaExceededException(decision.retryAfter());
        return id;
    }
    private void link(com.yrootlab.onmaru.operations.transaction.ConnectionScope scope,
                      ExplorationActor actor, ExplorationSnapshot result, String requestId,
                      String key, UUID admissionId) {
        if (admissionId == null || actor.type() != ExplorationActorType.MEMBER) return;
        var now = result.run().createdAt();
        credits.reserveAndLinkAndEnqueue(scope, actor.subject(), requestId, key, admissionId,
                new RunCreationPayload(result.explorationId(), actor.type().name() + ":" + actor.subject(),
                        result.stateVersion(), now, now.plus(Duration.ofSeconds(20)), 1, "LLM", requestId));
    }
}
