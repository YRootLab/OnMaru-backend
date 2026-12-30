package com.yrootlab.onmaru.web.admission;

import com.yrootlab.onmaru.operations.admission.AdmissionPolicy;
import com.yrootlab.onmaru.operations.admission.AdmissionObservationSink;
import com.yrootlab.onmaru.operations.admission.AdmissionService;
import com.yrootlab.onmaru.operations.admission.AdmissionStore;
import com.yrootlab.onmaru.operations.admission.InMemoryAdmissionStore;
import com.yrootlab.onmaru.operations.admission.OperationBudget;
import com.yrootlab.onmaru.operations.admission.SubjectType;
import com.yrootlab.onmaru.web.exploration.JourneyAiTestQuotaProperties;
import com.yrootlab.onmaru.web.exploration.JourneyAiAdmissionPolicyResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.micrometer.core.instrument.MeterRegistry;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableConfigurationProperties(JourneyAiTestQuotaProperties.class)
public class AdmissionWebConfiguration {

    @Bean
    @ConditionalOnMissingBean(AdmissionStore.class)
    AdmissionStore admissionStore() {
        return new InMemoryAdmissionStore();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AdmissionService admissionService(
            AdmissionStore store,
            Clock clock,
            ObjectProvider<MeterRegistry> meterRegistryProvider) {
        var meterRegistry = meterRegistryProvider.getIfAvailable();
        var sink = meterRegistry == null
                ? AdmissionObservationSink.NOOP
                : new MicrometerAdmissionObservationSink(meterRegistry);
        return new AdmissionService(store, clock, sink);
    }

    @Bean
    AdmissionPolicy admissionPolicy(
            @Value("${onmaru.discovery.api.rate-limit-per-minute:120}") int discoveryReadPerMinute) {
        return new AdmissionPolicy(Duration.ofMinutes(1), List.of(
                new OperationBudget("login.start", SubjectType.IP, 20),
                new OperationBudget("review.create.external", SubjectType.IP, 30),
                new OperationBudget("discovery.read", SubjectType.IP, discoveryReadPerMinute),
                new OperationBudget("journey.ai", SubjectType.GUEST, 2, Duration.ofDays(1), 1),
                new OperationBudget("journey.ai", SubjectType.MEMBER, 5, Duration.ofDays(1), 1),
                new OperationBudget("presence.warmth", SubjectType.CLIENT_ID, 3, Duration.ofSeconds(1)),
                new OperationBudget("presence.warmth.room", SubjectType.ROOM_ID, 50, Duration.ofSeconds(1)),
                // limit=1000/day는 실질적으로 무제한; activeLimit=10이 IP당 동시 SSE 상한
                new OperationBudget("presence.stream", SubjectType.IP, 1000, Duration.ofDays(1), 10)
        ));
    }

    @Bean
    JourneyAiAdmissionPolicyResolver journeyAiAdmissionPolicyResolver(
            AdmissionPolicy admissionPolicy, JourneyAiTestQuotaProperties testQuota, org.springframework.beans.factory.ObjectProvider<com.yrootlab.onmaru.security.qa.QaLoginController> testers) {
        return new JourneyAiAdmissionPolicyResolver(admissionPolicy, testQuota, id -> {
            var accounts = testers.getIfAvailable();
            return accounts != null && accounts.isTester(id);
        });
    }

    @Bean
    TrustedProxyProperties trustedProxyProperties(
            @Value("${onmaru.web.trusted-proxy-ips:127.0.0.1}") String rawIps) {
        var ips = Arrays.stream(rawIps.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
        return new TrustedProxyProperties(ips);
    }

    @Bean
    ClientIdentityResolver clientIdentityResolver(TrustedProxyProperties trustedProxyProperties) {
        return new ClientIdentityResolver(trustedProxyProperties);
    }

    @Bean
    AdmissionFilter admissionFilter(
            AdmissionService admissionService,
            AdmissionPolicy admissionPolicy,
            ClientIdentityResolver clientIdentityResolver,
            @Value("${onmaru.discovery.api.enabled:false}") boolean discoveryEnabled) {
        return new AdmissionFilter(admissionService, admissionPolicy, clientIdentityResolver, discoveryEnabled);
    }
}
