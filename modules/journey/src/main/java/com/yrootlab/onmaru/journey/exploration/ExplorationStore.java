package com.yrootlab.onmaru.journey.exploration;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ExplorationStore {

    void create(ExplorationState state, UUID initialTurnId, String query, Instant createdAt);

    /** Caller-owned transaction variant; adapters may override to use the supplied connection. */
    default void create(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                        ExplorationState state, UUID initialTurnId, String query, Instant createdAt) {
        create(state, initialTurnId, query, createdAt);
    }

    Optional<ExplorationState> find(UUID explorationId);

    Optional<StoredExplorationTurn> findTurn(UUID explorationId, UUID clientTurnId);

    void appendTurn(UUID explorationId, StoredExplorationTurn turn);

    default void appendTurn(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                            UUID explorationId, StoredExplorationTurn turn) {
        appendTurn(explorationId, turn);
    }

    void update(ExplorationState state);

    default void update(com.yrootlab.onmaru.journey.worker.JourneyTransactionContext context,
                        ExplorationState state) { update(state); }

    ExplorationRun claimRun(UUID explorationId, UUID runId, Instant startedAt, String stage);

    ExplorationRun finishRun(
            UUID explorationId,
            UUID runId,
            ExplorationRunStatus terminalStatus,
            ExplorationRunOutcome outcome,
            Instant finishedAt);

    ExplorationPage list(ExplorationActor actor, int limit, String cursor, Instant now);

    ExplorationTurnPage listTurns(UUID explorationId, int limit, String cursor);

    boolean delete(ExplorationActor actor, UUID explorationId, Instant deletedAt);

    void deleteExpiredGuests(Instant now);
}
