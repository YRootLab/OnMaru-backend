package com.yrootlab.onmaru.integration.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yrootlab.onmaru.integration.ai.plan.AiPlanWireCodec;
import com.yrootlab.onmaru.integration.ai.plan.DefaultPlanAuthorityGate;
import com.yrootlab.onmaru.journey.worker.AiProposalException;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.*;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PlanAuthorityGateTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AiPlanWireCodec codec = new AiPlanWireCodec();
    private final DefaultPlanAuthorityGate gate = new DefaultPlanAuthorityGate(codec);

    @Test
    void consumesPairedAi170TransitionFixturesAt115fb1fd() throws Exception {
        for (String name : List.of("accepted-plan-context-transition-continue", "accepted-plan-context-transition-reset",
                "rejected-plan-context-transition-change-hash", "rejected-plan-context-transition-clarify",
                "rejected-plan-context-transition-failed", "rejected-plan-context-transition-remove-hash",
                "rejected-plan-context-transition-unknown")) {
            com.fasterxml.jackson.databind.JsonNode fixture;
            try (var stream = getClass().getResourceAsStream("/ai-plan-execute/" + name + ".json")) {
                fixture = mapper.readTree(stream);
            }
            var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").path("request")));
            byte[] payload = mapper.writeValueAsBytes(fixture.path("payload"));
            if (name.startsWith("accepted")) {
                var approved = gate.approve(request, codec.readPlan(payload), request.versions());
                assertThat(approved.plan().contextTransition().name()).isEqualTo(name.endsWith("reset") ? "RESET" : "CONTINUE");
                assertThat(codec.planHash(approved.plan())).isEqualTo(approved.plan().planHash());
                if (name.endsWith("continue")) {
                    var alternative = new SafeQueryRequest(request.schemaVersion(), request.runId(), "그거 말고 다른 데 추천해줘",
                            request.confirmedContext(), request.authorityBounds(), request.versions(), request.limits(), request.conversationContext());
                    assertThat(gate.approve(alternative, approved.plan(), request.versions()).plan().contextTransition())
                            .isEqualTo(ContextTransition.CONTINUE);
                }
            } else {
                assertThatThrownBy(() -> gate.approve(request, codec.readPlan(payload), request.versions()))
                        .as(name).isInstanceOf(AiProposalException.class);
            }
        }
    }

    @Test
    void contextTransitionIsClosedHashBoundAndLegacyOmissionKeepsItsHash() throws Exception {
        var fixture = fixture("hybrid");
        var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").get("request")));
        var legacy = (ObjectNode) fixture.get("payload");
        var old = codec.readPlan(mapper.writeValueAsBytes(legacy));
        assertThat(codec.planHash(old)).isEqualTo(old.planHash());
        var legacyNull = codec.readPlan(mapper.writeValueAsBytes(legacy.deepCopy().putNull("contextTransition")));
        assertThat(codec.planHash(legacyNull)).isEqualTo(old.planHash());
        assertThat(mapper.readTree(codec.write(legacyNull)).has("contextTransition")).isFalse();
        for (String signal : List.of("CONTINUE", "RESET")) {
            var candidate = legacy.deepCopy().put("contextTransition", signal);
            var unsigned = codec.readPlan(mapper.writeValueAsBytes(candidate));
            assertThat(codec.planHash(unsigned)).isNotEqualTo(old.planHash());
            // Independent Python hashlib/json UTF-8 vectors over the pinned AI hybrid fixture.
            assertThat(codec.planHash(unsigned)).isEqualTo("CONTINUE".equals(signal)
                    ? "sha256:98024cfa2ce8df57ada5bdc59740c3026dbc9f0f3ae27789c9ff97029692cc5e"
                    : "sha256:2f0ac15455e4284bb8919a0d8ad3ada49440d4f722f3d1875d930dc758779f40");
            assertThatThrownBy(() -> gate.approve(request, unsigned, request.versions()))
                    .isInstanceOf(AiProposalException.class);
            var binding = gate.approve(request, rehashed(candidate), request.versions());
            assertThat(mapper.readTree(codec.write(binding.plan())).path("contextTransition").asText()).isEqualTo(signal);
            var ask = candidate.deepCopy();
            ask.set("stepSummary", mapper.createObjectNode().put("decision", "ASK"));
            assertThatThrownBy(() -> gate.approve(request, rehashed(ask), request.versions()))
                    .isInstanceOf(AiProposalException.class);
            var malformedDiagnostic = candidate.deepCopy().put("failureCode", 123);
            assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(malformedDiagnostic)))
                    .isInstanceOf(AiProposalException.class);
        }
        for (var unsupported : List.of(mapper.getNodeFactory().textNode("reset"), mapper.getNodeFactory().numberNode(0),
                mapper.getNodeFactory().booleanNode(true))) {
            var candidate = legacy.deepCopy();
            candidate.set("contextTransition", unsupported);
            assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(candidate))).isInstanceOf(AiProposalException.class);
        }
    }

    @Test
    void acceptsPinnedPythonFixturesAndComputesIdenticalUnicodePlanHash() throws Exception {
        for (String name : List.of("sql_only", "hybrid")) {
            var fixture = fixture(name);
            var plan = codec.readPlan(mapper.writeValueAsBytes(fixture.get("payload")));
            var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").get("request")));
            var binding = gate.approve(request, plan, request.versions());
            assertThat(binding.plan()).isEqualTo(plan);
            assertThat(codec.planHash(plan)).isEqualTo(plan.planHash());
            assertThat(mapper.readTree(codec.write(request))).isEqualTo(fixture.path("context").get("request"));
        }
    }

    @Test
    void rejectsHashTamperingVersionDriftAndFilterExpansion() throws Exception {
        var fixture = fixture("sql_only");
        var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").get("request")));
        var original = (ObjectNode) fixture.get("payload");
        var tampered = original.deepCopy();
        tampered.put("planHash", "sha256:" + "b".repeat(64));
        assertThatThrownBy(() -> gate.approve(request, codec.readPlan(mapper.writeValueAsBytes(tampered)), request.versions()))
                .isInstanceOf(AiProposalException.class);
        var drift = new Versions("corpus-2", request.versions().configHash(), "questions-1", 7);
        var plan = codec.readPlan(mapper.writeValueAsBytes(original));
        assertThatThrownBy(() -> gate.approve(request, plan, drift)).isInstanceOf(AiProposalException.class);
        var expanded = original.deepCopy();
        ((ObjectNode) expanded.get("proposedFilters")).putNull("regionCodes");
        var expandedPlan = codec.readPlan(mapper.writeValueAsBytes(expanded));
        assertThatThrownBy(() -> gate.approve(request, expandedPlan, request.versions())).isInstanceOf(AiProposalException.class);

        var pinnedExpansion = original.deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode) pinnedExpansion.path("proposedFilters").path("pinnedPlaceIds"))
                .add("place-2");
        var unhashedPinnedExpansion = codec.readPlan(mapper.writeValueAsBytes(pinnedExpansion));
        pinnedExpansion.put("planHash", codec.planHash(unhashedPinnedExpansion));
        var pinnedExpansionPlan = codec.readPlan(mapper.writeValueAsBytes(pinnedExpansion));
        assertThatThrownBy(() -> gate.approve(request, pinnedExpansionPlan, request.versions()))
                .isInstanceOf(AiProposalException.class);
    }

    @Test
    void rejectsUnknownMissingDuplicateAndCoercedFields() throws Exception {
        var body = (ObjectNode) fixture("sql_only").get("payload");
        var extra = body.deepCopy().put("rawQuestion", "private");
        assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(extra))).isInstanceOf(AiProposalException.class);
        var missing = body.deepCopy(); missing.remove("semanticQuery");
        assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(missing))).isInstanceOf(AiProposalException.class);
        var coerced = body.deepCopy(); ((ObjectNode)coerced.get("proposedFilters")).put("publicOnly", "true");
        assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(coerced))).isInstanceOf(AiProposalException.class);
        assertThatThrownBy(() -> codec.readPlan("{\"runId\":\"a\",\"runId\":\"b\"}".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(AiProposalException.class);
    }

    @Test
    void rejectsSchemaInvalidIdentifiersDuplicatesOversizedFiltersAndQueryGrant() throws Exception {
        var fixture = fixture("sql_only");
        var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").get("request")));

        var duplicate = (ObjectNode) fixture.get("payload").deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode) duplicate.path("proposedFilters").path("excludedPlaceIds"))
                .add("place-9");
        assertThatThrownBy(() -> gate.approve(request, rehashed(duplicate), request.versions()))
                .isInstanceOf(AiProposalException.class);

        var oversized = (ObjectNode) fixture.get("payload").deepCopy();
        var excluded = (com.fasterxml.jackson.databind.node.ArrayNode) oversized.path("proposedFilters").path("excludedPlaceIds");
        excluded.removeAll();
        for (int index = 0; index <= 1_000; index++) excluded.add("place-" + index);
        assertThatThrownBy(() -> gate.approve(request, rehashed(oversized), request.versions()))
                .isInstanceOf(AiProposalException.class);

        var malformed = (ObjectNode) fixture.get("payload").deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode) malformed.path("proposedFilters").path("excludedPlaceIds"))
                .add("contains space");
        assertThatThrownBy(() -> gate.approve(request, rehashed(malformed), request.versions()))
                .isInstanceOf(AiProposalException.class);

        var plan = codec.readPlan(mapper.writeValueAsBytes(fixture.get("payload")));
        assertThatThrownBy(() -> new ApprovedPlanBinding(plan).forExecution("contains space"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keepsV1CompatibleAndValidatesV2StepsOnlyWhenExplicitlyEnabled() throws Exception {
        var fixture = fixture("sql_only");
        var request = codec.readSafeQuery(mapper.writeValueAsBytes(fixture.path("context").get("request")));
        var v1 = codec.readPlan(mapper.writeValueAsBytes(fixture.get("payload")));
        assertThat(v1.steps()).isNull();
        assertThat(gate.approve(request, v1, request.versions()).plan()).isEqualTo(v1);

        ObjectNode candidate = (ObjectNode) fixture.get("payload").deepCopy();
        var steps = candidate.putArray("steps");
        var step = steps.addObject().put("stepId", "step-1").put("tool", "search_places")
                .put("filterHash", request.authorityBounds().filters().filterHash()).put("maxCandidates", 30);
        step.set("arguments", mapper.createObjectNode());
        step.set("dependsOn", mapper.createArrayNode());
        var previous = System.getProperty("ONMARU_ENABLE_PLAN_V2");
        try {
            System.setProperty("ONMARU_ENABLE_PLAN_V2", "true");
            var unsigned = codec.readPlan(mapper.writeValueAsBytes(candidate));
            candidate.put("planHash", codec.planHash(unsigned));
            System.setProperty("ONMARU_ENABLE_PLAN_V2", "false");
            assertThatThrownBy(() -> codec.readPlan(mapper.writeValueAsBytes(candidate)))
                    .isInstanceOf(AiProposalException.class);
            System.setProperty("ONMARU_ENABLE_PLAN_V2", "true");
            var enabled = codec.readPlan(mapper.writeValueAsBytes(candidate));
            assertThat(gate.approve(request, enabled, request.versions()).plan().steps()).hasSize(1);

            ObjectNode badTool = candidate.deepCopy();
            ((ObjectNode) badTool.path("steps").get(0)).put("tool", "delete_places");
            assertThatThrownBy(() -> gate.approve(request, rehashed(badTool), request.versions()))
                    .isInstanceOf(AiProposalException.class);
            for (String field : List.of("filterHash")) {
                var missingHash = candidate.deepCopy();
                ((ObjectNode) missingHash.path("steps").get(0)).remove(field);
                assertThatThrownBy(() -> gate.approve(request, rehashed(missingHash), request.versions()))
                        .isInstanceOf(AiProposalException.class);
            }
            var nullHash = candidate.deepCopy();
            ((ObjectNode) nullHash.path("steps").get(0)).putNull("filterHash");
            assertThatThrownBy(() -> gate.approve(request, rehashed(nullHash), request.versions()))
                    .isInstanceOf(AiProposalException.class);
            var mismatchedHash = candidate.deepCopy();
            ((ObjectNode) mismatchedHash.path("steps").get(0)).put("filterHash", "sha256:" + "f".repeat(64));
            assertThatThrownBy(() -> gate.approve(request, rehashed(mismatchedHash), request.versions()))
                    .isInstanceOf(AiProposalException.class);
            var malformedHash = candidate.deepCopy();
            ((ObjectNode) malformedHash.path("steps").get(0)).put("filterHash", "not-a-digest");
            assertThatThrownBy(() -> gate.approve(request, rehashed(malformedHash), request.versions()))
                    .isInstanceOf(AiProposalException.class);
            ObjectNode tooMany = candidate.deepCopy();
            for (int i = 2; i <= 5; i++) tooMany.withArray("steps").addObject().put("stepId", "step-" + i).put("tool", "search_places");
            assertThatThrownBy(() -> gate.approve(request, rehashed(tooMany), request.versions()))
                    .isInstanceOf(AiProposalException.class);
        } finally {
            if (previous == null) System.clearProperty("ONMARU_ENABLE_PLAN_V2"); else System.setProperty("ONMARU_ENABLE_PLAN_V2", previous);
        }
    }

    @Test
    void approvesPinnedRecommendationWithUnboundedNullPlaceIdsAndAllFiveRoutes() throws Exception {
        var fixture = fixture("hybrid");
        var baseRequest = (ObjectNode) fixture.path("context").get("request").deepCopy();
        ((ObjectNode) baseRequest.path("authorityBounds").path("filters")).putNull("placeIds");
        var request = codec.readSafeQuery(mapper.writeValueAsBytes(baseRequest));

        var basePlan = (ObjectNode) fixture.get("payload").deepCopy();
        ((ObjectNode) basePlan.path("proposedFilters")).putNull("placeIds");
        ((ObjectNode) basePlan.path("questionFrame")).put("operation", "RECOMMEND");
        ((ObjectNode) basePlan.path("questionFrame")).withArray("targetPlaceIds").removeAll();
        ((ObjectNode) basePlan.path("retrievalExpression")).withArray("publicEntityIds").removeAll();

        record RouteSpec(String route, String retrievalMode, String reasonCode, List<String> fields, String semanticQuery, ObjectNode clarification) {}
        var specs = List.of(
                new RouteSpec("SQL_ONLY", "NONE", "CANONICAL_FACT_ONLY", List.of("PUBLIC_ADDRESS"), null, null),
                new RouteSpec("LEXICAL_ONLY", "LEXICAL_ONLY", "EXACT_PUBLIC_TERM", List.of(), "quiet hanok", null),
                new RouteSpec("DENSE_ONLY", "DENSE_ONLY", "SINGLE_SEMANTIC_TOPIC", List.of(), "quiet hanok", null),
                new RouteSpec("HYBRID", "HYBRID", "COMPOSITE_QUERY", List.of(), "quiet hanok", null),
                new RouteSpec("SQL_PLUS_RETRIEVAL", "HYBRID", "CANONICAL_FACT_WITH_RETRIEVAL", List.of("PUBLIC_ADDRESS"), "quiet hanok", null),
                new RouteSpec("CLARIFY_OR_SCOPE", "NONE", "AMBIGUOUS_TARGET", List.of(), null,
                        mapper.createObjectNode().put("reason", "AMBIGUOUS_TARGET").put("questionCode", "CHOOSE_TARGET"))
        );

        for (var spec : specs) {
            var candidate = basePlan.deepCopy();
            candidate.put("route", spec.route());
            candidate.put("retrievalMode", spec.retrievalMode());
            var reasons = candidate.putArray("reasonCodes");
            reasons.add(spec.reasonCode());
            var fields = candidate.putArray("requestedCanonicalFields");
            spec.fields().forEach(fields::add);
            if (spec.semanticQuery() == null) {
                candidate.putNull("semanticQuery");
            } else {
                candidate.put("semanticQuery", spec.semanticQuery());
            }
            if (spec.clarification() == null) {
                candidate.putNull("clarification");
            } else {
                candidate.set("clarification", spec.clarification());
            }
            PlanProposal approved = rehashed(candidate);
            var binding = gate.approve(request, approved, request.versions());
            assertThat(binding.plan().proposedFilters().placeIds()).isNull();
            assertThat(binding.plan().proposedFilters().pinnedPlaceIds()).containsExactly("place-1");
        }
    }

    private PlanProposal rehashed(ObjectNode document) throws Exception {
        var withoutUpdatedHash = codec.readPlan(mapper.writeValueAsBytes(document));
        document.put("planHash", codec.planHash(withoutUpdatedHash));
        return codec.readPlan(mapper.writeValueAsBytes(document));
    }

    private com.fasterxml.jackson.databind.JsonNode fixture(String route) throws Exception {
        try (var stream = getClass().getResourceAsStream("/ai-plan-execute/accepted-plan-" + route + ".json")) {
            return mapper.readTree(stream);
        }
    }
}
