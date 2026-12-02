package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.journey.exploration.*;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator.RunCreationPayload;
import com.yrootlab.onmaru.operations.transaction.TransactionCoordinator;
import java.time.Duration;
import java.util.UUID;

/** Shared application transaction boundary for create and createTurn. */
final class ExplorationCreateFacade {
    private final ExplorationService service;
    private final TransactionCoordinator transactions;
    private final JourneyCreditTransactionCoordinator credits;
    ExplorationCreateFacade(ExplorationService service, TransactionCoordinator transactions,
                             JourneyCreditTransactionCoordinator credits) {
        this.service = service; this.transactions = transactions; this.credits = credits;
    }
    ExplorationSnapshot create(ExplorationActor actor, CreateExplorationCommand command,
                               String requestId, String key, UUID admissionId) {
        return transactions.inTransaction(scope -> {
            var result = service.create(actor, command);
            link(scope, actor, result, requestId, key, admissionId);
            return result;
        });
    }
    ExplorationSnapshot createTurn(ExplorationActor actor, UUID explorationId,
                                   CreateExplorationTurnCommand command,
                                   String requestId, String key, UUID admissionId) {
        return transactions.inTransaction(scope -> {
            var result = service.createTurn(actor, explorationId, command);
            link(scope, actor, result, requestId, key, admissionId);
            return result;
        });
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
