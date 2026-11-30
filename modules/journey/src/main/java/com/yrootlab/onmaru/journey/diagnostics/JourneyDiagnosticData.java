package com.yrootlab.onmaru.journey.diagnostics;

import java.util.*;

/** A closed, bounded numeric/code projection; never a free-text AI payload. */
public record JourneyDiagnosticData(Map<String,Object> summary, String failureCode, Map<String,Object> versions) {
    private static final Set<String> FAILURES = Set.of("SAFETY_BLOCKED","OUT_OF_SCOPE","CLARIFY_NEEDED","QU_REJECTED",
            "QU_FALLBACK","NO_CANDIDATES","EVIDENCE_DROPPED","GENERATION_SKIPPED","AI_TIMEOUT","PROVIDER_ERROR");
    private static final Set<String> CODES = Set.of("RESOLVED","PARTIAL","AMBIGUOUS","UNVERIFIABLE","OUT_OF_SCOPE","UNKNOWN","REJECTED",
            "ASK","ANSWER","CLARIFY_NEEDED","QU_REJECTED","QU_FALLBACK","NO_CANDIDATES","NO_RELEVANT_CANDIDATES",
            "EVIDENCE_DROPPED","GENERATION_SKIPPED","SAFETY_BLOCKED","MISSING_REQUIRED_SLOT","MISSING_REGION","SEMANTIC_LOSS",
            "AMBIGUOUS_TARGET","CONFLICTING_CONDITIONS","UNSUPPORTED_SCOPE","INSUFFICIENT_CONTEXT","SUFFICIENT_CONTEXT");
    private static final Set<String> SLOTS = Set.of("region","regionCode","destination","category","target","area","interests","travel_party",
            "time_budget","mobility","anchor","place","theme","activity","duration","budget","time","preferences");
    private static final Set<String> COUNT_KEYS = Set.of("retrieved","filtered","reranked","selected","accepted","dropped","bm25","vector",
            "lexical","dense","fused","retrieval","candidates","evidence","beforeFilters","afterFilters","beforeRerank","afterRerank",
            "revoked","unsupported","not_public","missing_source","insufficient_evidence","catalog","generation","validation",
            "backendPlan","backendExecute","prepare","plan","execute","interpretation","queryUnderstanding","total","planning","grounding","rerank");
    public JourneyDiagnosticData {
        summary = sanitize(summary);
        if (failureCode != null && !FAILURES.contains(failureCode)) throw new IllegalArgumentException("invalid diagnostic failure code");
        versions = versions == null ? Map.of() : Map.copyOf(versions);
    }
    public static Map<String,Object> sanitize(Map<String,Object> input) {
        if (input == null) return Map.of();
        var out = new LinkedHashMap<String,Object>();
        for (var e : input.entrySet()) {
            var value = e.getValue();
            switch (e.getKey()) {
                case "llmUsed","llmFallback","generated" -> { if (!(value instanceof Boolean)) throw invalid(); out.put(e.getKey(),value); }
                case "evidencePassedCount" -> out.put(e.getKey(),number(value,1_000_000));
                case "interpretationStatus","decision","decisionReason","generationSkipReason" -> {
                    if (value != null) { if (!(value instanceof String s)) throw invalid(); out.put(e.getKey(),CODES.contains(s.toUpperCase(Locale.ROOT))?s.toUpperCase(Locale.ROOT):"OTHER"); }
                }
                case "filledSlots" -> {
                    if (!(value instanceof List<?> list) || list.size()>32) throw invalid();
                    for (var x:list) if (!(x instanceof String s)) throw invalid();
                    out.put(e.getKey(),list.stream().map(x -> SLOTS.contains(x)?x:"OTHER").distinct().toList());
                }
                case "candidateCounts","evidenceDroppedCounts","latenciesMs" -> {
                    if (!(value instanceof Map<?,?> map) || map.size()>32) throw invalid();
                    var values = new TreeMap<String,Object>();
                    for (var x:map.entrySet()) {
                        if (!(x.getKey() instanceof String key)) throw invalid();
                        values.put(COUNT_KEYS.contains(key)?key:"OTHER",number(x.getValue(),e.getKey().equals("latenciesMs")?300_000:1_000_000));
                    }
                    out.put(e.getKey(),Map.copyOf(values));
                }
                case "versions" -> { /* Only authoritative BE versions are retained, never arbitrary AI version strings. */ }
                default -> throw invalid();
            }
        }
        return Map.copyOf(out);
    }
    private static Number number(Object value, int max) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue()<0 || n.doubleValue()>max) throw invalid();
        return n;
    }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("invalid diagnostic summary"); }
}
