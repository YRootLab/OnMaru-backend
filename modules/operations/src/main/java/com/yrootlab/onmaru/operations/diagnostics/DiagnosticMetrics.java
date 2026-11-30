package com.yrootlab.onmaru.operations.diagnostics;

import java.time.Instant;
import java.util.Map;

/** A cohort of received turns, never a collection of user identifiers or text. */
public record DiagnosticMetrics(Instant from, Instant to, long received, long diagnosed, long terminal,
        long cancelled, long answered, long nonAnswered, long firstTurns, long firstTurnsObserved,
        long firstTurnClarifications, long llmAttempted, long llmFallback, long llmUnknown,
        long providerFailures, long latencySamples, Double backendP95Ms, Double answerP95Ms,
        Double clarificationP95Ms, Map<String,Long> funnel) {
    public DiagnosticMetrics { funnel=Map.copyOf(funnel); }
    public long eligible() { return terminal-cancelled; }
    public long unknownTermination() { return received-terminal; }
    public Rate answerProxy() { return new Rate(answered,eligible()); }
    public Rate nonAnswerProxy() { return new Rate(nonAnswered,eligible()); }
    public Rate firstTurnClarificationRate() { return new Rate(firstTurnClarifications,firstTurnsObserved); }
    public Rate llmFallbackRate() { return new Rate(llmFallback,llmAttempted); }
    public String answerableQueryRate() { return "NOT_MEASURED"; }
    public String falseRejectionRate() { return "NOT_MEASURED"; }
    public record Rate(long numerator,long denominator,Double value) {
        public Rate(long numerator,long denominator) { this(numerator,denominator,denominator==0?null:(double)numerator/denominator); }
    }
}
