package com.yrootlab.onmaru.integration.ai.plan;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.yrootlab.onmaru.journey.worker.AiProposalException;
import com.yrootlab.onmaru.journey.worker.WorkerDegradedReason;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.TreeMap;

/** Closed, non-coercing JSON at the AI boundary. No HTTP payload is logged. */
public final class AiPlanWireCodec {
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);

    public SafeQueryRequest readSafeQuery(byte[] body) {
        try {
            if (body.length > 262_144) throw invalid();
            return mapper.readerFor(SafeQueryRequest.class)
                    .without(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                    .readValue(body);
        } catch (Exception e) { throw invalid(); }
    }
    public PlanProposal readPlan(byte[] body) { return readDiagnostic(body, PlanProposal.class); }
    public ExecutionResult readResult(byte[] body) { return readDiagnostic(body, ExecutionResult.class); }

    private <T> T readDiagnostic(byte[] body, Class<T> type) {
        try {
            if (body.length > 262_144) throw invalid();
            var root = (ObjectNode) mapper.readTree(body);
            if (type == PlanProposal.class) {
                if (!root.has("contextTransition")) root.putNull("contextTransition");
                else if (!root.get("contextTransition").isNull() && (!root.get("contextTransition").isTextual()
                        || !java.util.Set.of("CONTINUE", "RESET").contains(root.get("contextTransition").textValue()))) throw invalid();
                if (!root.has("steps")) root.putNull("steps");
                if (!root.get("steps").isNull() && !planV2Enabled()) validatePlanV2Disabled();
                if (!root.get("steps").isNull()) normalizePlanSteps(root.get("steps"));
            }
            if (!root.has("stepSummary")) root.putNull("stepSummary");
            if (!root.has("failureCode")) root.putNull("failureCode");
            try {
                java.util.Map<String,Object> summary=root.get("stepSummary").isNull()?null:
                        mapper.convertValue(root.get("stepSummary"),new com.fasterxml.jackson.core.type.TypeReference<java.util.Map<String,Object>>(){});
                var failure=root.get("failureCode");
                if(!failure.isNull() && !failure.isTextual()) throw new IllegalArgumentException();
                var data=new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(summary,failure.isNull()?null:failure.textValue(),java.util.Map.of());
                if(summary!=null) root.set("stepSummary",mapper.valueToTree(data.summary()));
            } catch (IllegalArgumentException diagnosticValidationFailure) {
                if (type == PlanProposal.class && !root.path("contextTransition").isNull()) throw invalid();
                com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.reportFailure("wire_validation");
                root.putNull("stepSummary");root.putNull("failureCode");
            }
            if(type==ExecutionResult.class)validateReportedTiers(root);
            return mapper.treeToValue(root,type);
        } catch (Exception e) { throw invalid(); }
    }

    static boolean planV2Enabled() {
        return Boolean.parseBoolean(System.getProperty("ONMARU_ENABLE_PLAN_V2",
                System.getenv().getOrDefault("ONMARU_ENABLE_PLAN_V2", "false")));
    }
    private static void validatePlanV2Disabled() { throw invalid(); }
    private static void normalizePlanSteps(JsonNode steps) {
        if (!steps.isArray()) throw invalid();
        for (JsonNode item : steps) {
            if (!item.isObject()) throw invalid();
            ObjectNode step = (ObjectNode) item;
            if (!step.has("arguments")) step.set("arguments", JsonNodeFactory.instance.objectNode());
            if (!step.has("filterHash")) step.putNull("filterHash");
            if (!step.has("dependsOn")) step.set("dependsOn", JsonNodeFactory.instance.arrayNode());
            if (!step.has("maxCandidates")) step.put("maxCandidates", 30);
        }
    }

    private void validateReportedTiers(JsonNode root) {
        for(var item:root.path("evidence").path("evidence"))validateTier(item);
        for(var place:root.path("proposal").path("places"))for(var claim:place.path("reasonClaims"))validateTier(claim);
        for(var claim:root.path("proposal").path("summaryClaims"))validateTier(claim);
        var proposal=root.path("proposal");
        var status=proposal.get("unverifiedConditionsStatus");
        var conditions=proposal.get("unverifiedConditions");
        if(status!=null && !status.isNull() && (!status.isTextual() || !java.util.Set.of("NOT_REPORTED","REPORTED").contains(status.textValue())))throw invalid();
        if(conditions!=null && !conditions.isNull() && (!conditions.isArray() || conditions.size()>20))throw invalid();
        if(status!=null && status.isTextual() && "NOT_REPORTED".equals(status.textValue()) && conditions!=null && conditions.isArray() && !conditions.isEmpty())throw invalid();
    }
    private void validateTier(JsonNode node) {
        if(node.has("tier") && (!node.get("tier").isTextual() || !java.util.Set.of("A","B","C").contains(node.get("tier").textValue())))throw invalid();
        if(node.has("supportType") && !node.get("supportType").isNull() && (!node.get("supportType").isTextual() || !java.util.Set.of("CANONICAL_VALUE","HISTORICAL_FACT","VERIFIED_RELATION","CONDITIONAL_PREFERENCE","INTERPRETATION").contains(node.get("supportType").textValue())))throw invalid();
    }

    public byte[] write(Object value) {
        try {
            if (value instanceof PlanProposal plan) {
                ObjectNode root = mapper.valueToTree(plan);
                if (plan.contextTransition() == null) root.remove("contextTransition");
                return mapper.writeValueAsBytes(root);
            }
            if (value instanceof SafeQueryRequest request) {
                // AI W0 contract: filters.placeIds/categoryCodes are nullable but REQUIRED keys.
                // Only the optional top-level conversationContext may be omitted.
                ObjectNode root = mapper.valueToTree(request);
                if (request.conversationContext() == null) root.remove("conversationContext");
                return mapper.writeValueAsBytes(root);
            }
            return mapper.writeValueAsBytes(value);
        }
        catch (Exception e) { throw invalid(); }
    }

    private <T> T read(byte[] body, Class<T> type) {
        try {
            if (body.length > 262_144) throw invalid();
            return mapper.readValue(body, type);
        } catch (Exception e) { throw invalid(); }
    }

    public String planHash(PlanProposal plan) {
        ObjectNode root = mapper.valueToTree(plan);
        root.remove("planHash"); root.remove("semanticQuery");
        if (plan.steps() == null) root.remove("steps");
        if (plan.contextTransition() == null) root.remove("contextTransition");
        root.remove("stepSummary"); root.remove("failureCode");
        if (plan.semanticQuery() == null) root.putNull("semanticQueryHash");
        else root.put("semanticQueryHash", digest(plan.semanticQuery().getBytes(StandardCharsets.UTF_8)));
        try { return digest(mapper.writeValueAsBytes(sorted(root))); }
        catch (Exception e) { throw invalid(); }
    }

    private JsonNode sorted(JsonNode node) {
        if (node.isObject()) {
            var fields = new TreeMap<String, JsonNode>();
            node.fields().forEachRemaining(entry -> fields.put(entry.getKey(), sorted(entry.getValue())));
            ObjectNode result = mapper.createObjectNode(); fields.forEach(result::set); return result;
        }
        if (node.isArray()) { ArrayNode result = mapper.createArrayNode(); node.forEach(value -> result.add(sorted(value))); return result; }
        return node;
    }

    private static String digest(byte[] bytes) {
        try { return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    static AiProposalException invalid() { return new AiProposalException(WorkerDegradedReason.AI_INVALID_RESPONSE); }
}
