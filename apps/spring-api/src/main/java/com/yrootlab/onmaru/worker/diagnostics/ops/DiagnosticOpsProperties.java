package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("onmaru.journey.diagnostics.ops")
public record DiagnosticOpsProperties(@DefaultValue("true") boolean aggregationEnabled,
        @DefaultValue("false") boolean alertsEnabled,@DefaultValue("unconfigured") String policyVersion,
        @DefaultValue("20") long minSamples,Double nonAnswerRate,Double answerRateDrop,
        Double backendP95Ms,Double providerErrorRate,@DefaultValue("DISABLED") SinkMode sinkMode,
        @DefaultValue("") String discordWebhookUrl,
        @DefaultValue("2s") Duration discordConnectTimeout,
        @DefaultValue("5s") Duration discordRequestTimeout) {
    public enum SinkMode { DISABLED, LOCAL, DISCORD }
    public DiagnosticAlertPolicy policy(){return new DiagnosticAlertPolicy(alertsEnabled,policyVersion,minSamples,nonAnswerRate,answerRateDrop,backendP95Ms,providerErrorRate);}
}
