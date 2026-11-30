package com.yrootlab.onmaru.operations.diagnostics;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
class DiagnosticAlertPolicyTests {
    private DiagnosticMetrics sample(long total,long answers,long latencies,Double p95) {
        return new DiagnosticMetrics(Instant.EPOCH,Instant.EPOCH.plusSeconds(3600),total,total,total,0,answers,total-answers,
                0,0,0,0,0,total,0,latencies,p95,null,null,Map.of());
    }
    @Test void noLabelsNoSamplesAndDisabledAlertsAreNotInvented() {
        var empty=sample(0,0,0,null);
        assertThat(empty.answerableQueryRate()).isEqualTo("NOT_MEASURED");
        assertThat(empty.falseRejectionRate()).isEqualTo("NOT_MEASURED");
        assertThat(empty.answerProxy().value()).isNull();
        assertThat(new DiagnosticAlertPolicy(true,"v1",20,.15,.2,2000d,.1).exceeded(empty,null)).isEmpty();
        assertThat(new DiagnosticAlertPolicy(false,"v1",1,0d,0d,0d,0d).exceeded(sample(5,0,5,1000d),sample(5,5,5,100d))).isEmpty();
    }
    @Test void thresholdsUseIndependentKnownSampleDenominatorsAndBaseline() {
        var policy=new DiagnosticAlertPolicy(true,"v1",20,.15,.2,2000d,.1);
        assertThat(policy.exceeded(sample(100,50,2,9000d),sample(100,90,100,100d)))
                .containsExactlyInAnyOrder(DiagnosticAlertPolicy.Rule.NON_ANSWER_PROXY_RATE,DiagnosticAlertPolicy.Rule.ANSWER_PROXY_RATE_DROP);
        assertThat(policy.exceeded(sample(100,90,100,3000d),null)).containsExactly(DiagnosticAlertPolicy.Rule.BACKEND_P95_MS);
        assertThatThrownBy(()->new DiagnosticAlertPolicy(true,"x",1,Double.NaN,null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
}
