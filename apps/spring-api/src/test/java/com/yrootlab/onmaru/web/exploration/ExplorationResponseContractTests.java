package com.yrootlab.onmaru.web.exploration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.exploration.ExplorationClarification;
import com.yrootlab.onmaru.journey.exploration.ExplorationRun;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunOutcome;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.exploration.ExplorationSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExplorationResponseContractTests {

    @Test
    void clarificationRunResponseSerializesTheCompletePublicLoopContract() {
        var now = Instant.parse("2026-12-04T00:00:00Z");
        var clarification = new ExplorationClarification(
                "clarification-1", "UNSUPPORTED_CONDITION", "conditions", "기준을 조금 더 알려주세요.",
                "어떤 분위기를 원하시나요?",
                List.of(new ExplorationClarification.Choice("quiet", "조용한 곳")),
                true, true, 2, 4);
        var run = new ExplorationRun(UUID.randomUUID(), ExplorationRunStatus.COMPLETED, "LLM", null,
                ExplorationRunOutcome.CLARIFICATION_REQUIRED, clarification, now, now, now.plusSeconds(20));
        var snapshot = new ExplorationSnapshot(UUID.randomUUID(), 1, null, run, now);

        var json = new ObjectMapper().findAndRegisterModules()
                .valueToTree(ExplorationResponse.RunResponse.from(snapshot));

        assertThat(json.path("schemaVersion").asText()).isEqualTo("1.3");
        var actual = json.path("clarification");
        assertThat(actual.path("slot").asText()).isEqualTo("conditions");
        assertThat(actual.path("preface").asText()).isEqualTo("기준을 조금 더 알려주세요.");
        assertThat(actual.path("options").get(0).path("id").asText()).isEqualTo("quiet");
        assertThat(actual.path("allowSkip").asBoolean()).isTrue();
        assertThat(actual.path("round").asInt()).isEqualTo(2);
        assertThat(actual.path("maxRounds").asInt()).isEqualTo(4);
    }
    @Test
    void snapshotsExposeOnlyActiveRunEventsUrls() {
        var now = Instant.parse("2026-12-06T00:00:00Z");
        var explorationId = UUID.randomUUID();
        var runId = UUID.randomUUID();
        for (var status : ExplorationRunStatus.values()) {
            var run = new ExplorationRun(runId, status, "LLM", null, null, null,
                    now, now, now.plusSeconds(20));
            var snapshot = new ExplorationSnapshot(explorationId, 1, null, run, now);
            var expected = status == ExplorationRunStatus.QUEUED || status == ExplorationRunStatus.RUNNING
                    ? "/api/v1/explorations/" + explorationId + "/runs/" + runId + "/events" : null;
            assertThat(ExplorationResponse.RunResponse.from(snapshot).eventsUrl()).isEqualTo(expected);
            assertThat(ExplorationResponse.RunResponse.from(explorationId, run).eventsUrl()).isEqualTo(expected);
        }
    }
}
