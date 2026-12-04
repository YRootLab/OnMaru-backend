package com.yrootlab.onmaru.journey.worker.plan;

import com.yrootlab.onmaru.journey.exploration.ExplorationClarification;
import com.yrootlab.onmaru.journey.worker.*;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.*;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.*;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Spring-owned orchestration. A reserved run is never replayed after ambiguous downstream effects. */
public final class PlanExecuteAiProposalClient implements AiProposalClient {
    private final AiPlanExecuteClient client;
    private final PlanAuthorityGate gate;
    private final SafeQueryFactory requests;
    private final CurrentVersions versions;
    private final ApprovedBindingStore bindings;
    private final QueryGrantIssuer grants;
    private final ProgressCapabilityIssuer progress;
    private final ExecutionResultMapper mapper;
    private final Clock clock;
    private final com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink diagnostics;
    private static final int MAX_RESERVATIONS=10_000;
    private final Map<UUID,Boolean> attemptedRuns=new LinkedHashMap<>(256,0.75f,false) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID,Boolean> eldest) { return size()>MAX_RESERVATIONS; }
    };

    public PlanExecuteAiProposalClient(AiPlanExecuteClient client, PlanAuthorityGate gate, SafeQueryFactory requests,
            CurrentVersions versions, ApprovedBindingStore bindings, QueryGrantIssuer grants,
            ProgressCapabilityIssuer progress, ExecutionResultMapper mapper, Clock clock) {
        this(client,gate,requests,versions,bindings,grants,progress,mapper,clock,
                com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.NOOP);
    }
    public PlanExecuteAiProposalClient(AiPlanExecuteClient client, PlanAuthorityGate gate, SafeQueryFactory requests,
            CurrentVersions versions, ApprovedBindingStore bindings, QueryGrantIssuer grants,
            ProgressCapabilityIssuer progress, ExecutionResultMapper mapper, Clock clock,
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink diagnostics) {
        this.diagnostics=diagnostics;
        this.client=client;this.gate=gate;this.requests=requests;this.versions=versions;this.bindings=bindings;
        this.grants=grants;this.progress=progress;this.mapper=mapper;this.clock=clock;
    }

    @Override public boolean requiresCandidatePreload() { return false; }

    @Override public JourneyWorkerPlan propose(JourneyWorkerRequest request,CandidatePayload candidates) {
        Map<String,Object> versionMap=Map.of();
        com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData observed=null;
        String phase="prepare"; long phaseStarted=System.nanoTime();
        try {
            requireBeforeDeadline(request);
            reserve(request.runId());
            var context=new CallContext(request.requestId(),request.runId(),request.traceId(),request.deadlineAt());
            var safe=requests.create(request,candidates);
            if(!request.runId().equals(safe.runId())) throw invalid();
            versionMap = diagnosticVersions(safe.versions());
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.bestEffort("safe_query",
                    ()->diagnostics.safeQuery(request.runId(),safe.safeQuery(),diagnosticVersions(safe.versions())));
            phase="backendPlan"; phaseStarted=System.nanoTime();
            var plan=client.plan(safe,context);
            var binding=gate.approve(safe,plan,versions.current());
            var planDiagnostic = timed(diagnosticData(plan.stepSummary(),plan.failureCode(),versionMap),phase,phaseStarted);
            observed=planDiagnostic;
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.bestEffort("plan_summary",
                    ()->diagnostics.summary(request.runId(),planDiagnostic));
            if(plan.route()==Route.CLARIFY_OR_SCOPE) {
                return JourneyWorkerPlan.clarificationRequired(toClarification(plan.clarification())).withDiagnostics(planDiagnostic);
            }
            bindings.bind(binding, request.deadlineAt());
            String grant=plan.route().requiresLookup()?grants.issue(binding,request.deadlineAt()):null;
            String capability=progress.issue(binding,request.deadlineAt());
            requireBeforeDeadline(request);
            gate.approve(safe,plan,versions.current());
            var approved=binding.forExecution(grant);
            phase="backendExecute"; phaseStarted=System.nanoTime();
            var result=client.execute(approved,context,capability);
            requireBeforeDeadline(request);
            if(!plan.versions().equals(versions.current()) || !plan.runId().equals(result.runId())
                    || !plan.planHash().equals(result.planHash()) || !plan.versions().equals(result.versions())) throw invalid();
            var mapped = mapper.map(binding,result,candidates);
            var summary = new java.util.LinkedHashMap<String,Object>(result.stepSummary()==null ? planDiagnostic.summary() : result.stepSummary());
            var latencies = new java.util.LinkedHashMap<String,Object>();
            if (planDiagnostic.summary().get("latenciesMs") instanceof Map<?,?> old) old.forEach((k,v)->latencies.put(k.toString(),v));
            if (summary.get("latenciesMs") instanceof Map<?,?> current) current.forEach((k,v)->latencies.put(k.toString(),v));
            // Keep the backend's measured plan duration when execute supplies its own summary.
            if (planDiagnostic.summary().get("latenciesMs") instanceof Map<?,?> old) latencies.put("backendPlan",old.get("backendPlan"));
            summary.put("latenciesMs",latencies);
            var data = diagnosticData(summary,
                    result.failureCode()==null ? planDiagnostic.failureCode() : result.failureCode(),versionMap);
            return mapped.withDiagnostics(timed(data,phase,phaseStarted));
        } catch(AiProposalException e) {
            recordFailure(request,observed,versionMap,phase,phaseStarted,e);
            throw e;
        } catch(RuntimeException e) {
            var unavailable=unavailable();
            recordFailure(request,observed,versionMap,phase,phaseStarted,unavailable);
            throw unavailable;
        }
    }

    private static com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData diagnosticData(
            Map<String,Object> summary,String failure,Map<String,Object> versions) {
        try { return new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(summary,failure,versions); }
        catch (IllegalArgumentException invalidDiagnostic) {
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.reportFailure("summary_validation");
            return new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(Map.of(),null,versions);
        }
    }

    private static com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData timed(
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData data,String phase,long started) {
        var summary=new java.util.LinkedHashMap<String,Object>(data.summary());
        var latencies=new java.util.LinkedHashMap<String,Object>();
        if(summary.get("latenciesMs") instanceof Map<?,?> old) old.forEach((k,v)->latencies.put(k.toString(),v));
        latencies.put(phase,Math.min(300_000d,Math.max(0d,(System.nanoTime()-started)/1_000_000d)));
        summary.put("latenciesMs",latencies);
        return new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(summary,data.failureCode(),data.versions());
    }
    private void recordFailure(JourneyWorkerRequest request,
            com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData observed,Map<String,Object> versions,
            String phase,long started,AiProposalException failure) {
        if(request==null || request.runId()==null) return;
        try {
            var data=new com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticData(observed==null?Map.of():observed.summary(),
                    failure.degradedReason()==WorkerDegradedReason.AI_TIMEOUT?"AI_TIMEOUT":"PROVIDER_ERROR",versions);
            diagnostics.summary(request.runId(),timed(data,phase,started));
        } catch(RuntimeException diagnosticFailure) { com.yrootlab.onmaru.journey.diagnostics.JourneyDiagnosticSink.reportFailure("failure_summary"); }
    }

    private static Map<String,Object> diagnosticVersions(Versions v) {
        if(v==null) return Map.of();
        var out=new java.util.LinkedHashMap<String,Object>();
        if(v.corpusRevision()!=null) out.put("corpusRevision",v.corpusRevision());
        if(v.configHash()!=null) out.put("configHash",v.configHash());
        if(v.questionDictionaryVersion()!=null) out.put("questionDictionaryVersion",v.questionDictionaryVersion());
        out.put("sourceRevocationSequence",v.sourceRevocationSequence());
        return Map.copyOf(out);
    }

    private synchronized void reserve(UUID runId) {
        if(runId==null || attemptedRuns.containsKey(runId))
            throw new AiProposalException(WorkerDegradedReason.AI_SERVICE_UNAVAILABLE);
        attemptedRuns.put(runId, Boolean.TRUE);
    }
    private static ExplorationClarification toClarification(Clarification clarification) {
        String code=clarification!=null && clarification.questionCode()!=null ? clarification.questionCode() : "SUPPORTED_TRAVEL_SCOPE";
        String reason=clarification!=null && clarification.reason()!=null ? clarification.reason() : "UNSUPPORTED_SCOPE";
        String question=switch(code) {
            case "CHOOSE_TARGET" -> "어떤 장소를 기준으로 안내해 드릴까요?";
            case "RESOLVE_CONDITIONS" -> "서로 다른 조건 중 어떤 기준을 우선할까요?";
            case "PRESERVE_MEANING" -> "요청하신 의미를 정확히 이해할 수 있도록 여행 조건을 조금 더 구체적으로 알려주시겠어요?";
            default -> "안내 가능한 여행 지역이나 주제를 조금 더 구체적으로 알려주시겠어요?";
        };
        return new ExplorationClarification(code, reason, slotFor(code, reason), null, question,
                java.util.List.of(), true, false, 1, 3);
    }
    private static String slotFor(String questionCode, String reason) {
        if ("CHOOSE_TARGET".equals(questionCode)) return "target";
        if ("RESOLVE_CONDITIONS".equals(questionCode)) return "conditions";
        if ("PRESERVE_MEANING".equals(questionCode)) return "meaning";
        if (reason != null && reason.startsWith("REGION_")) return "region";
        return "scope";
    }
    private void requireBeforeDeadline(JourneyWorkerRequest request) {
        if(request==null || request.deadlineAt()==null || !clock.instant().isBefore(request.deadlineAt()))
            throw new AiProposalException(WorkerDegradedReason.AI_TIMEOUT);
    }
    private static AiProposalException invalid() { return new AiProposalException(WorkerDegradedReason.AI_INVALID_RESPONSE); }
    private static AiProposalException unavailable() { return new AiProposalException(WorkerDegradedReason.AI_SERVICE_UNAVAILABLE); }
}
