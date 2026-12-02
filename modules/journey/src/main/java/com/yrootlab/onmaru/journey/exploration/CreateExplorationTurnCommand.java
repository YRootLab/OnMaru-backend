package com.yrootlab.onmaru.journey.exploration;

import java.util.UUID;

public record CreateExplorationTurnCommand(
        UUID clientTurnId,
        int baseVersion,
        String query,
        String regionCode,
        String clarificationId,
        String slot, String optionId, String choiceId, String text, boolean skip) {
    public CreateExplorationTurnCommand(UUID id, int version, String query, String region, String clarificationId) { this(id, version, query, region, clarificationId, null, null, null, null, false); }
}
