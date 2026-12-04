package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.journey.diagnostics.JourneyReactionType;
import com.yrootlab.onmaru.journey.exploration.*;
import com.yrootlab.onmaru.operations.admission.*;
import com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore;
import com.yrootlab.onmaru.web.common.idempotency.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import java.time.*;
import java.util.*;

@RestController
public final class JourneyReactionController {
    private final ExplorationActorResolver actors;
    private final IdempotencyService idempotency;
    private final ObjectProvider<JdbcJourneyDiagnosticStore> stores;
    private final AdmissionService admission;
    private final Clock clock;
    JourneyReactionController(ExplorationActorResolver actors,IdempotencyService idempotency,
            ObjectProvider<JdbcJourneyDiagnosticStore> stores,AdmissionService admission,Clock clock) {
        this.actors=actors;this.idempotency=idempotency;this.stores=stores;this.admission=admission;this.clock=clock;
    }
    @Operation(summary="여정 턴 사용자 반응 기록",description="반응 종류와 UUID 이벤트 식별자만 기록하며 자유입력 내용은 받지 않습니다.")
    @PostMapping("/api/v1/explorations/{explorationId}/turns/{turnId}/reactions")
    ResponseEntity<Map<String,Object>> react(@PathVariable UUID explorationId,@PathVariable UUID turnId,
            @RequestBody Map<String,Object> body,
            @RequestHeader(name=IdempotencyKey.HEADER,required=false) String key,
            @CookieValue(name="__Host-onmaru-session",required=false) String session,
            @CookieValue(name=ExplorationActorResolver.GUEST_COOKIE,required=false) String guest) {
        var idempotencyKey=IdempotencyKey.fromHeader(key);
        var actor=actors.resolve(session,guest).actor();
        if(body==null || !body.keySet().equals(Set.of("eventId","type"))) throw new ExplorationInputInvalidException("body");
        UUID eventId;JourneyReactionType type;
        try {
            if(!(body.get("eventId") instanceof String id) || !(body.get("type") instanceof String t)) throw new IllegalArgumentException();
            eventId=UUID.fromString(id);type=JourneyReactionType.valueOf(t);
        } catch(IllegalArgumentException e){throw new ExplorationInputInvalidException("body");}
        var store=stores.getIfAvailable();if(store==null) throw new ExplorationNotFoundException();
        store.assertCanReact(explorationId,turnId,actor,clock.instant());
        String path="/api/v1/explorations/"+explorationId+"/turns/"+turnId+"/reactions";
        var response=idempotency.execute(new IdempotencyCommand(idempotencyKey.value(),actor.type()+":"+actor.subject(),
                "POST",path,IdempotencyFingerprint.sha256("POST",path,"journey.reaction",body)),()-> {
            var subjectType=actor.type()==ExplorationActorType.MEMBER?SubjectType.MEMBER:SubjectType.GUEST;
            var policy=new AdmissionPolicy(Duration.ofMinutes(1),List.of(new OperationBudget("journey.reaction",subjectType,60)));
            var decision=admission.admit(new AdmissionRequest("journey.reaction",new AdmissionSubject(subjectType,actor.subject())),policy);
            if(!decision.allowed()) throw new ExplorationQuotaExceededException(decision.retryAfter());
            store.react(explorationId,turnId,actor,eventId,type,clock.instant());
            return IdempotentResponse.accepted(Map.of("schemaVersion","1.3","eventId",eventId,"accepted",true));
        });
        @SuppressWarnings("unchecked") var result=(Map<String,Object>)response.body();
        return ResponseEntity.status(response.status()).cacheControl(CacheControl.noStore()).body(result);
    }
}
