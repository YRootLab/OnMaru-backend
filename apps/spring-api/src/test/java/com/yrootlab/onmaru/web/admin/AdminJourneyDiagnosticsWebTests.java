package com.yrootlab.onmaru.web.admin;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.admin.auth.*;
import com.yrootlab.onmaru.operations.diagnostics.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes=OnMaruApplication.class,properties="onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class AdminJourneyDiagnosticsWebTests {
    @Autowired MockMvc mvc;
    @MockitoBean AdminAuthenticator auth;
    @MockitoBean DiagnosticOperationsPort store;
    @MockitoBean Clock clock;
    private static final String ROOT="/api/v1/admin/journey-diagnostics";
    @BeforeEach void setup(){when(clock.instant()).thenReturn(Instant.parse("2026-11-30T16:00:00Z"));when(clock.getZone()).thenReturn(ZoneOffset.UTC);when(clock.withZone(any())).thenAnswer(i->Clock.fixed(clock.instant(),i.getArgument(0)));}
    void admin(){when(auth.authenticate(any())).thenReturn(new AdminPrincipal(UUID.randomUUID(),"operator@example.invalid",AdminRole.ADMIN));}
    @Test void everyRouteAuthenticatesBeforeValidationAndRejectsNonAdmin() throws Exception {
        when(auth.authenticate(any())).thenThrow(new AdminAuthenticationException());
        for(var path:List.of("/failures?limit=invalid","/daily?day=invalid","/failures/invalid/evaluation-candidate"))mvc.perform(get(ROOT+path).header("Authorization","Bearer invalid")).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control","no-store"));
        mvc.perform(get(ROOT+"/daily").cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session","ordinary-user"))).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
        doReturn(new AdminPrincipal(UUID.randomUUID(),"editor@example.invalid",AdminRole.EDITOR)).when(auth).authenticate(any());
        mvc.perform(get(ROOT+"/daily").header("Authorization","Bearer editor")).andExpect(status().isForbidden());verifyNoInteractions(store);
    }
    @Test void cursorIsSignedAndBoundToPageSizeDateAndReasonAndExportHasOnlySafeFields() throws Exception {
        admin();var turn=UUID.randomUUID();var time=Instant.parse("2026-11-30T01:00:00Z");
        var row=new DiagnosticOperationsPort.Failure(turn,UUID.randomUUID(),time,"FAILED","AI_TIMEOUT","[REDACTED] 여행",Map.of());
        when(store.failures(any(),any(),any(),eq(2),any())).thenReturn(List.of(row,row));
        var result=mvc.perform(get(ROOT+"/failures").header("Authorization","Bearer admin").param("limit","1").param("from","2026-11-30").param("to","2026-11-30").param("code","AI_TIMEOUT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nextCursor").isString()).andReturn();
        var token=new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getResponse().getContentAsString()).get("nextCursor").textValue();
        clearInvocations(store);
        for(var code:List.of("PROVIDER_ERROR","AI_TIMEOUT"))mvc.perform(get(ROOT+"/failures").header("Authorization","Bearer admin").param("limit","2").param("from","2026-11-30").param("to","2026-11-30").param("code",code).param("cursor",token)).andExpect(status().isBadRequest());
        mvc.perform(get(ROOT+"/failures").header("Authorization","Bearer admin").param("limit","1").param("from","2026-11-30").param("to","2026-11-30").param("code","AI_TIMEOUT").param("cursor",token+"x")).andExpect(status().isBadRequest());
        verifyNoInteractions(store);
        when(store.candidate(turn)).thenReturn(Optional.of(new DiagnosticOperationsPort.Candidate("[REDACTED] 여행","AI_TIMEOUT")));
        mvc.perform(get(ROOT+"/failures/"+turn+"/evaluation-candidate").header("Authorization","Bearer admin")).andExpect(status().isOk()).andExpect(jsonPath("$.maskedQuery").value("[REDACTED] 여행")).andExpect(jsonPath("$.failureCode").value("AI_TIMEOUT")).andExpect(jsonPath("$.turnId").doesNotExist()).andExpect(jsonPath("$.runId").doesNotExist());
        when(store.candidate(turn)).thenReturn(Optional.empty());
        mvc.perform(get(ROOT+"/failures/"+turn+"/evaluation-candidate").header("Authorization","Bearer admin")).andExpect(status().isNotFound());
    }
    @Test void kstDayWindowCoverageAndUnknownLabelsAreExplicitAndQueryRangesBounded() throws Exception {
        admin();var start=Instant.parse("2026-11-30T15:00:00Z");var end=start.plusSeconds(86400);
        when(store.metrics(start,end)).thenReturn(new DiagnosticMetrics(start,end,0,0,0,0,0,0,0,0,0,0,0,0,0,0,null,null,null,Map.of()));
        mvc.perform(get(ROOT+"/daily").header("Authorization","Bearer admin")).andExpect(status().isOk()).andExpect(jsonPath("$.day").value("2026-12-01")).andExpect(jsonPath("$.answerableQueryRate").value("NOT_MEASURED")).andExpect(jsonPath("$.falseRejectionRate").value("NOT_MEASURED")).andExpect(jsonPath("$.answerProxy.denominator").value(0)).andExpect(jsonPath("$.coverage.unknownTermination").value(0)).andExpect(jsonPath("$.answerProxy.value").value(org.hamcrest.Matchers.nullValue())).andExpect(jsonPath("$.observations.backendP95Ms").value(org.hamcrest.Matchers.nullValue()));
        verify(store).metrics(start,end);clearInvocations(store);
        for(var query:List.of("/daily?day=2026-12-02","/daily?day=2026-01-01","/failures?limit=101","/failures?from=2026-10-01&to=2026-12-01"))mvc.perform(get(ROOT+query).header("Authorization","Bearer admin")).andExpect(status().isBadRequest());verifyNoInteractions(store);
    }
}
