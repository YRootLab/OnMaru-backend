package com.yrootlab.onmaru.journey.exploration;

import java.time.Instant;
import java.util.UUID;

public record StoredExplorationTurn(
        UUID clientTurnId,
        int baseVersion,
        String query,
        String regionCode,
        String clarificationId,
        String slot,
        String optionId,
        String choiceId,
        String text,
        boolean skip,
        ExplorationRun run,
        Instant createdAt) {

    public StoredExplorationTurn(UUID id, int version, String query, String region, String clarificationId, ExplorationRun run, Instant createdAt) {
        this(id, version, query, region, clarificationId, null, null, null, null, false, run, createdAt);
    }

    boolean matches(CreateExplorationTurnCommand command) {
        return baseVersion == command.baseVersion()
                && query.equals(command.query().trim())
                && java.util.Objects.equals(regionCode, normalize(command.regionCode()))
                && java.util.Objects.equals(clarificationId, command.clarificationId());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
