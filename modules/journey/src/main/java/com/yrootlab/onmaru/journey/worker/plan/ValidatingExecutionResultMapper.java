package com.yrootlab.onmaru.journey.worker.plan;

import com.yrootlab.onmaru.journey.worker.AiProposalException;
import com.yrootlab.onmaru.journey.exploration.GroundingDetails;
import com.yrootlab.onmaru.journey.worker.CandidatePayload;
import com.yrootlab.onmaru.journey.worker.JourneyCandidate;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerPlan;
import com.yrootlab.onmaru.journey.worker.WorkerDegradedReason;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ApprovedPlanBinding;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.ExecutionResult;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.Filters;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.PlanProposal;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.Versions;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.ExecutionResultMapper;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.PublicPlaceEligibilityChecker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Re-validates an untrusted AI ExecutionResult against the approved plan, the evidence it cites, and live public
 * catalog eligibility (or Spring's candidate set when no live checker is wired). Any mismatch is an invalid AI
 * response, so the worker falls back to the baseline board.
 */
public final class ValidatingExecutionResultMapper implements ExecutionResultMapper {

    static final String RESULT_SCHEMA = "ai-execute-result.v1";
    static final String NO_CANDIDATES = "NO_CANDIDATES";
    static final String NO_RELEVANT = "NO_RELEVANT_CANDIDATES";
    /** FailureStage values defined by the AI ValidatedProposal schema. */
    static final Set<String> FAILURE_STAGES = Set.of(
            "REQUEST", "INTERPRETATION", "PLANNING", "ROUTING", "QUOTA", "RETRIEVAL", "RETRIEVAL_EMPTY",
            "GENERATION", "VALIDATION", "DELIVERY");
    static final String PROPOSAL_SCHEMA = "ai-validated-proposal.v1";
    static final String EVIDENCE_SCHEMA = "ai-evidence-set.v1";
    static final int MAX_PLACES = 5;
    static final int MAX_EVIDENCE = 12;
    static final int MAX_CLAIMS = 12;
    static final int MAX_CLAIM_EVIDENCE = 3;

    private final PublicPlaceEligibilityChecker eligibilityChecker;

    public ValidatingExecutionResultMapper() {
        this(null);
    }

    public ValidatingExecutionResultMapper(PublicPlaceEligibilityChecker eligibilityChecker) {
        this.eligibilityChecker = eligibilityChecker;
    }

    @Override
    public JourneyWorkerPlan map(ApprovedPlanBinding binding, ExecutionResult result, CandidatePayload candidates) {
        if (binding == null || binding.plan() == null || result == null || candidates == null) {
            throw invalid();
        }
        PlanProposal plan = binding.plan();
        require(RESULT_SCHEMA.equals(result.schemaVersion()));
        require(plan.runId().equals(result.runId()));
        require(plan.planHash().equals(result.planHash()));
        require(plan.versions().equals(result.versions()));

        // Without a proposal generator the AI returns no proposal and no evidence for empty results
        // (NO_CANDIDATES, NO_RELEVANT_CANDIDATES). Those are empty results, not invalid responses.
        // With a generator the proposal is present and goes through the normal validation below.
        if (result.proposal() == null && result.evidence() == null) {
            if (NO_CANDIDATES.equals(result.resultReason()) || NO_RELEVANT.equals(result.resultReason())) {
                return new JourneyWorkerPlan(List.of(), "NO_RESULTS", Map.of(), null, null, result.resultReason());
            }
            throw invalid();
        }

        Map<String, Object> evidenceEnvelope = object(result.evidence());
        requireEnvelope(evidenceEnvelope, EVIDENCE_SCHEMA, plan);
        EvidenceIndex evidence = EvidenceIndex.from(evidenceEnvelope);

        Map<String, Object> proposal = object(result.proposal());
        requireEnvelope(proposal, PROPOSAL_SCHEMA, plan);
        List<Map<String, Object>> places = objects(proposal.get("places"));
        if (places.size() > MAX_PLACES) {
            throw invalid();
        }
        String retrievalStatus = text(proposal, "retrievalStatus");
        String generation = text(proposal, "generationStatus");
        // Empty grounding: the generator rejected every claim and left no places. That is an empty result.
        // Any other failure stage, or a rejected proposal that still carries places, stays invalid.
        boolean emptyRejected = places.isEmpty() && "REJECTED".equals(generation)
                && FAILURE_STAGES.contains(proposal.get("failureStage"));
        if (proposal.get("failureStage") != null && !emptyRejected) {
            throw invalid();
        }
        boolean noEvidence = "NO_EVIDENCE".equals(retrievalStatus);
        if (noEvidence && !places.isEmpty()) {
            throw invalid();
        }
        if (!noEvidence && !"COMPLETE".equals(retrievalStatus)
                && !"DEGRADED".equals(retrievalStatus)
                && !"NOT_RUN".equals(retrievalStatus)) {
            throw invalid();
        }
        if (!"GENERATED".equals(generation) && !"NOT_RUN".equals(generation) && !emptyRejected) {
            throw invalid();
        }
        // The AI states NO_RELEVANT_CANDIDATES explicitly when it selected nothing, so zero places are accepted
        // for that reason only. Without a reason, zero places while evidence allows places stay invalid.
        if (places.isEmpty() && !evidence.allowedPlaceIds().isEmpty()
                && !NO_RELEVANT.equals(result.resultReason()) && !noEvidence && !emptyRejected) {
            throw invalid();
        }
        List<String> placeIds = new ArrayList<>();
        for (Map<String, Object> place : places) {
            placeIds.add(text(place, "placeId"));
        }
        if (placeIds.size() != new HashSet<>(placeIds).size()) {
            throw invalid();
        }
        // The AI must preserve the candidate order it was given; a reorder is treated as a contract violation.
        if (!placeIds.equals(strings(list(proposal.get("candidatePlaceIds"))))) {
            throw invalid();
        }
        if (!placeIds.isEmpty() && !"GENERATED".equals(generation)) {
            throw invalid();
        }

        Filters filters = plan.proposedFilters();
        Set<String> eligibleRefs;
        if (eligibilityChecker != null) {
            eligibleRefs = placeIds.isEmpty()
                    ? Set.of()
                    : Set.copyOf(eligibilityChecker.eligiblePlaceIds(List.copyOf(placeIds), filters));
        } else {
            eligibleRefs = new HashSet<>();
            for (JourneyCandidate candidate : candidates.candidates()) {
                eligibleRefs.add(candidate.ref());
            }
        }
        Set<String> filterAllowed = filters == null || filters.placeIds() == null ? null : new HashSet<>(filters.placeIds());
        Set<String> excluded = filters == null || filters.excludedPlaceIds() == null
                ? Set.of() : new HashSet<>(filters.excludedPlaceIds());

        Set<String> claimIds = new HashSet<>();
        Map<String, String> placeReasons = new LinkedHashMap<>();
        Map<String,GroundingDetails.Place> placeGrounding=new LinkedHashMap<>();
        Set<String> published=Set.copyOf(placeIds);
        for (Map<String, Object> place : places) {
            String placeId = text(place, "placeId");
            if (!eligibleRefs.contains(placeId) || excluded.contains(placeId)
                    || (filterAllowed != null && !filterAllowed.contains(placeId))
                    || !evidence.allowedPlaceIds().contains(placeId)) {
                throw invalid();
            }
            List<Map<String, Object>> claims = objects(place.get("reasonClaims"));
            if (claims.isEmpty() || claims.size() > MAX_CLAIMS) {
                throw invalid();
            }
            List<String> reasonTexts = new ArrayList<>();
            List<GroundingDetails.Claim> groundedClaims=new ArrayList<>();
            for (Map<String, Object> claim : claims) {
                groundedClaims.add(validateClaim(claim, placeId, evidence, claimIds,published));
                reasonTexts.add(text(claim, "text"));
            }
            placeReasons.put(placeId, String.join(" ", reasonTexts));
            placeGrounding.put(placeId,new GroundingDetails.Place(groundedClaims));
        }
        List<Map<String, Object>> summaryClaims = objects(proposal.get("summaryClaims"));
        if (summaryClaims.size() > MAX_CLAIMS) {
            throw invalid();
        }
        List<String> summaryTexts = new ArrayList<>();
        List<GroundingDetails.Claim> summaryGrounding=new ArrayList<>();
        for (Map<String, Object> claim : summaryClaims) {
            summaryGrounding.add(validateClaim(claim, null, evidence, claimIds,published));
            summaryTexts.add(text(claim, "text"));
        }
        String summaryText = summaryTexts.isEmpty() ? null : String.join(" ", summaryTexts);

        var conditionStatus = conditionStatus(proposal.get("unverifiedConditionsStatus"));
        var conditions = conditionList(proposal.get("unverifiedConditions"));
        boolean updatesContext = !placeIds.isEmpty() && "GENERATED".equals(generation)
                && !"DEGRADED".equals(retrievalStatus) && plan.clarification() == null
                && plan.failureCode() == null && result.failureCode() == null;
        Map<String,List<String>> needState = updatesContext ? needState(plan) : Map.of();
        return new JourneyWorkerPlan(
                placeIds,
                placeIds.isEmpty() ? "NO_RESULTS" : "PROPOSAL",
                placeReasons,
                summaryText,
                null,
                placeIds.isEmpty() ? result.resultReason() : null).withGrounding(details(placeGrounding,summaryGrounding,conditionStatus,conditions)).withNeedState(needState)
                .withContextTransition(updatesContext ? (plan.contextTransition() == null
                        ? AiJourneyContracts.ContextTransition.CONTINUE : plan.contextTransition()) : null);
    }

    private static Map<String,List<String>> needState(PlanProposal plan) {
        Map<String,List<String>> state = new LinkedHashMap<>();
        if (plan.proposedFilters() != null && plan.proposedFilters().regionCodes() != null && plan.proposedFilters().regionCodes().size() == 1)
            state.put("where", List.of(plan.proposedFilters().regionCodes().getFirst()));
        if (plan.questionFrame() != null && plan.questionFrame().subjectConceptCodes() != null && !plan.questionFrame().subjectConceptCodes().isEmpty())
            state.put("what", List.copyOf(plan.questionFrame().subjectConceptCodes()));
        return Map.copyOf(state);
    }

    private static GroundingDetails.Claim validateClaim(Map<String, Object> claim, String expectedPlaceId,
                                      EvidenceIndex evidence, Set<String> claimIds,Set<String> published) {
        if (!claimIds.add(text(claim, "claimId"))) {
            throw invalid();
        }
        if (text(claim, "text").length() > 1000 || text(claim, "kind").isBlank()) {
            throw invalid();
        }
        List<String> evidenceIds = strings(list(claim.get("evidenceIds")));
        if (evidenceIds.isEmpty() || evidenceIds.size() > MAX_CLAIM_EVIDENCE
                || evidenceIds.size() != new HashSet<>(evidenceIds).size()) {
            throw invalid();
        }
        var tier=tier(claim);var kind=text(claim,"kind");var support=supportType(claim);var sources=new ArrayList<GroundingDetails.ReportedSource>();
        for (String evidenceId : evidenceIds) {
            var source=evidence.byId().get(evidenceId);
            if(source==null || !published.contains(source.placeId()) || expectedPlaceId!=null&&!expectedPlaceId.equals(source.placeId())) throw invalid();
            if(tier!=null || source.tier()!=null) require(Set.of("FACT","INTERPRETATION","PREFERENCE","CONNECTOR").contains(kind));
            // An explicit grade needs explicit support on every reference. Legacy null is never promoted.
            if(tier!=null) require(source.tier()!=null && tier.ordinal()<=source.tier().ordinal());
            if(tier==GroundingDetails.Tier.A || source.tier()==GroundingDetails.Tier.A) require("FACT".equals(kind));
            sources.add(source);
        }
        try{return new GroundingDetails.Claim(text(claim,"claimId"),kind,text(claim,"text"),tier,support,sources);}
        catch(IllegalArgumentException invalidMetadata){throw invalid();}
    }
    private static GroundingDetails details(Map<String,GroundingDetails.Place> places,List<GroundingDetails.Claim> summaries,GroundingDetails.ConditionStatus status,List<String> conditions) {
        try{return new GroundingDetails(places,summaries,GroundingDetails.VerificationScope.STRUCTURAL_ONLY,status,conditions);}
        catch(IllegalArgumentException invalidMetadata){throw invalid();}
    }
    private static GroundingDetails.SupportType supportType(Map<String,Object> item) {
        if(!item.containsKey("supportType") || item.get("supportType")==null)return null;
        if(!(item.get("supportType") instanceof String value))throw invalid();
        try{return GroundingDetails.SupportType.valueOf(value);}catch(IllegalArgumentException e){throw invalid();}
    }
    private static GroundingDetails.ConditionStatus conditionStatus(Object value) {
        if(value==null)return GroundingDetails.ConditionStatus.NOT_REPORTED;
        if(!(value instanceof String s))throw invalid();
        try{return GroundingDetails.ConditionStatus.valueOf(s);}catch(IllegalArgumentException e){throw invalid();}
    }
    private static List<String> conditionList(Object value) {
        if(value==null)return List.of();
        var values=strings(list(value));
        if(values.size()>20 || values.stream().anyMatch(v->v.isBlank()||v.length()>200))throw invalid();
        return values;
    }
    private static GroundingDetails.Tier tier(Map<String,Object> item) {
        if(!item.containsKey("tier"))return null;
        if(!(item.get("tier") instanceof String value))throw invalid();
        try{return GroundingDetails.Tier.valueOf(value);}catch(IllegalArgumentException invalidTier){throw invalid();}
    }

    /** Evidence set after structural checks: unique IDs/chunks, two chunks per place at most, places match. */
    private record EvidenceIndex(Map<String, GroundingDetails.ReportedSource> byId, Set<String> allowedPlaceIds) {

        static EvidenceIndex from(Map<String, Object> envelope) {
            List<String> allowed = strings(list(envelope.get("allowedPlaceIds")));
            if (allowed.size() != new HashSet<>(allowed).size()) {
                throw invalid();
            }
            List<Map<String, Object>> items = objects(envelope.get("evidence"));
            if (items.size() > MAX_EVIDENCE) {
                throw invalid();
            }
            Map<String, GroundingDetails.ReportedSource> placeById = new HashMap<>();
            Set<String> chunks = new HashSet<>();
            Map<String, Integer> perPlace = new HashMap<>();
            for (Map<String, Object> item : items) {
                String evidenceId = text(item, "evidenceId");
                String place = text(item, "placeId");
                if (placeById.containsKey(evidenceId) || !chunks.add(text(item, "chunkId"))
                        || !allowed.contains(place)) {
                    throw invalid();
                }
                if (nonNegative(item, "endOffset") <= nonNegative(item, "startOffset")) {
                    throw invalid();
                }
                if (perPlace.merge(place, 1, Integer::sum) > 2) {
                    throw invalid();
                }
                var tier=tier(item);
                String sourceId=item.containsKey("sourceId")?text(item,"sourceId"):null;
                String sourceRevision=item.containsKey("sourceRevision")?text(item,"sourceRevision"):null;
                if(tier!=null)require(sourceId!=null && sourceRevision!=null);
                try {placeById.put(evidenceId,new GroundingDetails.ReportedSource(evidenceId,place,sourceId,sourceRevision,tier));}
                catch(IllegalArgumentException invalidMetadata){throw invalid();}
            }
            if (!new HashSet<>(allowed).equals(perPlace.keySet())) {
                throw invalid();
            }
            return new EvidenceIndex(placeById, new HashSet<>(allowed));
        }

        String placeOf(String evidenceId) {
            return byId.containsKey(evidenceId)?byId.get(evidenceId).placeId():null;
        }
    }

    private static void requireEnvelope(Map<String, Object> value, String schema, PlanProposal plan) {
        require(schema.equals(value.get("schemaVersion")));
        require(plan.runId().toString().equals(value.get("runId")));
        require(plan.planHash().equals(value.get("planHash")));
        require(plan.versions().equals(versions(value.get("versions"))));
    }

    private static Versions versions(Object value) {
        Map<String, Object> map = object(value);
        return new Versions(text(map, "corpusRevision"), text(map, "configHash"),
                text(map, "questionDictionaryVersion"), nonNegative(map, "sourceRevocationSequence"));
    }

    private static Map<String, Object> object(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            throw invalid();
        }
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw invalid();
            }
            copy.put(key, entry.getValue());
        }
        return copy;
    }

    private static List<Map<String, Object>> objects(Object value) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list(value)) {
            result.add(object(item));
        }
        return result;
    }

    private static List<Object> list(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return new ArrayList<>(list);
        }
        throw invalid();
    }

    private static List<String> strings(List<?> values) {
        List<String> result = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof String text) || text.isBlank()) {
                throw invalid();
            }
            result.add(text);
        }
        return result;
    }

    private static String text(Map<String, Object> map, String key) {
        if (!(map.get(key) instanceof String text) || text.isBlank()) {
            throw invalid();
        }
        return text;
    }

    private static long nonNegative(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof Integer || value instanceof Long) || ((Number) value).longValue() < 0) {
            throw invalid();
        }
        return ((Number) value).longValue();
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw invalid();
        }
    }

    private static AiProposalException invalid() {
        return new AiProposalException(WorkerDegradedReason.AI_INVALID_RESPONSE);
    }
}
