package com.yrootlab.onmaru.web.admin;

import com.yrootlab.onmaru.admin.auth.*;
import com.yrootlab.onmaru.admin.pagination.AdminCursorCodec;
import com.yrootlab.onmaru.catalog.application.pagination.AdminCursor;
import com.yrootlab.onmaru.operations.diagnostics.DiagnosticOperationsPort;
import com.yrootlab.onmaru.web.common.error.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/v1/admin/journey-diagnostics")
public final class AdminJourneyDiagnosticsController {
    private static final ZoneId KST=ZoneId.of("Asia/Seoul");
    private final AdminAuthenticator auth;private final AdminCursorCodec cursors;
    private final ObjectProvider<DiagnosticOperationsPort> stores;private final Clock clock;
    public AdminJourneyDiagnosticsController(AdminAuthenticator auth,AdminCursorCodec cursors,ObjectProvider<DiagnosticOperationsPort> stores,Clock clock){this.auth=auth;this.cursors=cursors;this.stores=stores;this.clock=clock;}
    @Operation(summary="관리자 탐색 실패함",description="마스킹된 질문과 닫힌 단계 요약만 조회합니다. ADMIN 역할과 서명 cursor를 검증합니다.")
    @GetMapping("/failures")
    public ResponseEntity<?> failures(@RequestHeader(name="Authorization",required=false)String authorization,
            @RequestParam(required=false)String from,@RequestParam(required=false)String to,@RequestParam(required=false)String code,
            @RequestParam(defaultValue="20")String limit,@RequestParam(required=false)String cursor,HttpServletRequest request) {
        return guarded(authorization,request,()->{
            var today=LocalDate.now(clock.withZone(KST));var start=day(from,today.minusDays(6));var end=day(to,today);
            if(start.isAfter(end)||java.time.temporal.ChronoUnit.DAYS.between(start,end)>30)throw new IllegalArgumentException();
            int size=Integer.parseInt(limit);if(size<1||size>100||cursor!=null&&cursor.length()>4096||code!=null&&!code.matches("[A-Z][A-Z0-9_]{0,63}"))throw new IllegalArgumentException();
            String filter=start+"|"+end+"|"+Objects.toString(code,"");
            var previous=cursors.decodeOptional(cursor,"journey-diagnostic-failures",size,filter);
            var position=previous==null?null:new DiagnosticOperationsPort.Position(previous.timestamp(),previous.id());
            var rows=store().failures(start.atStartOfDay(KST).toInstant(),end.plusDays(1).atStartOfDay(KST).toInstant(),code,size+1,position);
            var page=rows.subList(0,Math.min(size,rows.size()));String next=null;
            if(rows.size()>size){var last=page.getLast();next=cursors.encode(new AdminCursor("journey-diagnostic-failures",size,filter,last.receivedAt(),last.turnId()));}
            var result=new LinkedHashMap<String,Object>();result.put("schemaVersion","1.2");result.put("items",page);result.put("nextCursor",next);return result;
        });
    }
    @Operation(summary="관리자 일일 탐색 관측 지표",description="AQR/잘못된 거절률은 라벨이 없어 NOT_MEASURED이며 관측 proxy는 별도 분자/분모로 제공합니다.")
    @GetMapping("/daily")
    public ResponseEntity<?> daily(@RequestHeader(name="Authorization",required=false)String authorization,@RequestParam(required=false)String day,HttpServletRequest request) {
        return guarded(authorization,request,()->{
            var date=day(day,LocalDate.now(clock.withZone(KST)));var metrics=store().metrics(date.atStartOfDay(KST).toInstant(),date.plusDays(1).atStartOfDay(KST).toInstant());
            var body=new LinkedHashMap<String,Object>();
            body.put("schemaVersion","1.2");body.put("day",date);body.put("timezone","Asia/Seoul");body.put("observations",metrics);
            body.put("answerableQueryRate","NOT_MEASURED");body.put("falseRejectionRate","NOT_MEASURED");
            body.put("answerProxy",metrics.answerProxy());body.put("nonAnswerProxy",metrics.nonAnswerProxy());
            body.put("firstTurnClarificationRate",metrics.firstTurnClarificationRate());body.put("llmFallbackRate",metrics.llmFallbackRate());
            body.put("coverage",Map.of("missingDiagnostic",metrics.received()-metrics.diagnosed(),"unknownTermination",metrics.unknownTermination(),
                    "unknownFirstTurn",metrics.firstTurns()-metrics.firstTurnsObserved(),"llmUnknown",metrics.llmUnknown()));
            return body;
        });
    }
    @Operation(summary="관리자 평가셋 후보 내보내기",description="원문·식별자·회원 해시·AI payload를 제외하고 maskedQuery/failureCode만 반환합니다.")
    @GetMapping("/failures/{turnId}/evaluation-candidate")
    public ResponseEntity<?> candidate(@RequestHeader(name="Authorization",required=false)String authorization,@PathVariable String turnId,HttpServletRequest request) {
        return guarded(authorization,request,()->store().candidate(UUID.fromString(turnId)).orElseThrow(NotFound::new));
    }
    private LocalDate day(String raw,LocalDate fallback) {
        var date=raw==null?fallback:LocalDate.parse(raw);var today=LocalDate.now(clock.withZone(KST));
        if(date.isAfter(today)||date.isBefore(today.minusDays(89)))throw new IllegalArgumentException();return date;
    }
    private DiagnosticOperationsPort store(){var store=stores.getIfAvailable();if(store==null)throw new IllegalStateException();return store;}
    private ResponseEntity<?> guarded(String authorization,HttpServletRequest request,Supplier<Object> operation) {
        try {if(auth.authenticate(authorization).role()!=AdminRole.ADMIN)return error(403,"FORBIDDEN",request);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(operation.get());}
        catch(AdminAuthenticationException e){return error(401,"AUTH_REQUIRED",request);}
        catch(AdminAuthenticationUnavailableException|AdminTokenStoreException e){return error(503,"SERVICE_UNAVAILABLE",request);}
        catch(NotFound e){return error(404,"NOT_FOUND",request);}
        catch(IllegalArgumentException e){return error(400,"VALIDATION_ERROR",request);}
        catch(IllegalStateException e){return error(503,"SERVICE_UNAVAILABLE",request);}
        catch(RuntimeException e){return error(500,"INTERNAL_ERROR",request);}
    }
    private ResponseEntity<ApiErrorResponse> error(int status,String code,HttpServletRequest request){var id=request.getAttribute(RequestIdFilter.ATTRIBUTE);return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(new ApiErrorResponse("1.2",code,code,id instanceof String s?s:UUID.randomUUID().toString(),Map.of()));}
    private static final class NotFound extends RuntimeException { }
}
