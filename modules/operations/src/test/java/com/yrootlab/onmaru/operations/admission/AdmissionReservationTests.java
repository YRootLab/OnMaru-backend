package com.yrootlab.onmaru.operations.admission;

import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

class AdmissionReservationTests {
    final InMemoryAdmissionStore store = new InMemoryAdmissionStore();
    final AdmissionRequest request = new AdmissionRequest("journey.ai", new AdmissionSubject(SubjectType.MEMBER, "member"));
    final AdmissionPolicy policy = new AdmissionPolicy(Duration.ofDays(1), List.of(new OperationBudget("journey.ai", SubjectType.MEMBER, 1, null, 2)));
    AdmissionService service(String time) { return new AdmissionService(store, Clock.fixed(Instant.parse(time), ZoneOffset.UTC)); }

    @Test void duplicateSettlementCannotReleaseAnotherRunsActiveSlot() {
        var service = service("2026-11-30T00:00:00Z");
        var activePolicy = new AdmissionPolicy(Duration.ofDays(1), List.of(new OperationBudget("journey.ai", SubjectType.MEMBER, 10, null, 1)));
        var first = UUID.randomUUID();
        assertThat(service.reserve(request, activePolicy, first).allowed()).isTrue();
        assertThat(service.settleRun(first, true)).isTrue();
        assertThat(service.reserve(request, activePolicy, UUID.randomUUID()).allowed()).isTrue();
        assertThat(service.settleRun(first, true)).isFalse();
        var rejected = service.reserve(request, activePolicy, UUID.randomUUID());
        assertThat(rejected.reason()).isEqualTo(AdmissionRejectionReason.ACTIVE_LIMIT);
    }

    @Test void unsuccessfulRunRefundsOnceEvenUnderConcurrentSettlement() throws Exception {
        var service = service("2026-11-29T14:59:59Z");
        var id = UUID.randomUUID(); var run = id;
        assertThat(service.reserve(request, policy, id).allowed()).isTrue();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = new ArrayList<Callable<Boolean>>();
            for (int i = 0; i < 20; i++) tasks.add(() -> service.settleRun(run, true));
            var results = pool.invokeAll(tasks);
            int settled = 0;
            for (var result : results) if (result.get()) settled++;
            assertThat(settled).isEqualTo(1);
        }
        assertThat(service.reserve(request, policy, UUID.randomUUID()).allowed()).isTrue();
        assertThat(service.reserve(request, policy, UUID.randomUUID()).allowed()).isFalse();
    }

    @Test void successfulRunKeepsDailyCharge() {
        var service = service("2026-11-29T14:59:59Z"); var id = UUID.randomUUID();
        assertThat(service.reserve(request, policy, id).allowed()).isTrue();
        assertThat(service.settle(id, false)).isTrue();
        assertThat(service.settle(id, true)).isFalse();
        assertThat(service.reserve(request, policy, UUID.randomUUID()).allowed()).isFalse();
    }

    @Test void previousDayRefundDoesNotRefundNewDaysCharge() {
        var before = service("2026-11-29T14:59:59Z"); var after = service("2026-11-29T15:00:00Z");
        var old = UUID.randomUUID();
        assertThat(before.reserve(request, policy, old).allowed()).isTrue();
        assertThat(after.reserve(request, policy, UUID.randomUUID()).allowed()).isTrue();
        assertThat(after.settle(old, true)).isTrue();
        assertThat(after.reserve(request, policy, UUID.randomUUID()).allowed()).isFalse();
    }
}
