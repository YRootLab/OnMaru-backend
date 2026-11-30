package com.yrootlab.onmaru.operations.diagnostics;

import java.util.*;

/** Thresholds are operational inputs, not approved product defaults. */
public record DiagnosticAlertPolicy(boolean enabled,String version,long minSamples,Double nonAnswerRate,
        Double answerRateDrop,Double backendP95Ms,Double providerErrorRate) {
    public DiagnosticAlertPolicy {
        if(version==null || !version.matches("[A-Za-z0-9_-]{1,64}") || minSamples<1) throw new IllegalArgumentException("invalid diagnostic alert policy");
        for(var v:new Double[]{nonAnswerRate,answerRateDrop,providerErrorRate}) if(v!=null && (!Double.isFinite(v)||v<0||v>1)) throw new IllegalArgumentException("invalid rate threshold");
        if(backendP95Ms!=null && (!Double.isFinite(backendP95Ms)||backendP95Ms<0||backendP95Ms>300000)) throw new IllegalArgumentException("invalid latency threshold");
    }
    public Set<Rule> exceeded(DiagnosticMetrics current,DiagnosticMetrics previous) {
        var rules=EnumSet.noneOf(Rule.class);
        if(!enabled || current.eligible()<minSamples) return rules;
        if(nonAnswerRate!=null && current.nonAnswerProxy().value()>nonAnswerRate) rules.add(Rule.NON_ANSWER_PROXY_RATE);
        if(answerRateDrop!=null && previous!=null && previous.eligible()>=minSamples
                && previous.answerProxy().value()-current.answerProxy().value()>answerRateDrop) rules.add(Rule.ANSWER_PROXY_RATE_DROP);
        if(backendP95Ms!=null && current.latencySamples()>=minSamples && current.backendP95Ms()!=null && current.backendP95Ms()>backendP95Ms) rules.add(Rule.BACKEND_P95_MS);
        if(providerErrorRate!=null && (double)current.providerFailures()/current.eligible()>providerErrorRate) rules.add(Rule.PROVIDER_ERROR_RATE);
        return rules;
    }
    public enum Rule { NON_ANSWER_PROXY_RATE, ANSWER_PROXY_RATE_DROP, BACKEND_P95_MS, PROVIDER_ERROR_RATE }
}
