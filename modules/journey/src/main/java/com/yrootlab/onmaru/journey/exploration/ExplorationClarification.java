package com.yrootlab.onmaru.journey.exploration;

import java.util.List;
public record ExplorationClarification(String id, String reason, String slot, String preface, String question, List<Choice> options, boolean allowFreeText, boolean allowSkip, int round, int maxRounds) {
    public record Choice(String id, String label) { }
    public ExplorationClarification(String id, String reason, String question, boolean allowFreeText) { this(id, reason, null, null, question, List.of(), allowFreeText, false, 1, 3); }
}
