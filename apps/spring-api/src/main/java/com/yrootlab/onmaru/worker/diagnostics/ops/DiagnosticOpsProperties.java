package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("onmaru.journey.diagnostics.ops")
public record DiagnosticOpsProperties(@DefaultValue("true") boolean aggregationEnabled,
        @DefaultValue("false") boolean alertsEnabled,@DefaultValue("unconfigured") String policyVersion,
        @DefaultValue("20") long minSamples,Double nonAnswerRate,Double answerRateDrop,
        Double backendP95Ms,Double providerErrorRate,@DefaultValue("DISABLED") SinkMode sinkMode) {
    public enum SinkMode { DISABLED, LOCAL }
    public DiagnosticAlertPolicy policy(){return new DiagnosticAlertPolicy(alertsEnabled,policyVersion,minSamples,nonAnswerRate,answerRateDrop,backendP95Ms,providerErrorRate);}
}
