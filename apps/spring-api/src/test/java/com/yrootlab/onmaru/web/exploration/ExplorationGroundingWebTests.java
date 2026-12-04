package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.journey.exploration.*;
import com.yrootlab.onmaru.catalog.application.query.detail.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Instant;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes=OnMaruApplication.class,properties="onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class ExplorationGroundingWebTests {
    @Autowired MockMvc mvc;
    @Autowired InMemoryPlaceDetailStore places;
    @MockitoBean ExplorationService explorations;
    @MockitoBean ExplorationActorResolver actors;
    private PlaceProjection publicPlace(){return PlaceProjection.publicPlace("p-895","카탈로그 장소","HANOK_VILLAGE",new RegionProjection("kr-45-jeonju","전주"),"공개 주소",new CoordinatesProjection(35.8,127.1),List.of(),"설명",List.of(),null);}
    @Test void feTurnResponseKeepsReasonsAndDistinguishesUnreportedConditionsFromConfirmedEmpty() throws Exception {
        var id=UUID.randomUUID();var member=ExplorationActor.member(UUID.randomUUID());
        when(actors.resolve(any(),any())).thenReturn(new ExplorationActorResolver.ResolvedExplorationActor(member,null));places.add(publicPlace());
        var source=new GroundingDetails.ReportedSource("e1","p-895","src-1","rev-1",GroundingDetails.Tier.A);
        var claim=new GroundingDetails.Claim("c1","FACT","기존 이유",GroundingDetails.Tier.A,List.of(source));
        var grounding=new GroundingDetails(Map.of("p-895",new GroundingDetails.Place(List.of(claim))),List.of(),null,null,List.of());
        var response=new TurnResponse("COMPLETED","PROPOSAL","기존 요약",null,null,null,null,grounding);
        var turn=new ExplorationTurn(UUID.randomUUID(),"마스킹된 질문",Instant.now(),UUID.randomUUID(),response,List.of("p-895"),Map.of("p-895","기존 이유"),null);
        when(explorations.listTurns(eq(member),eq(id),eq(20),isNull())).thenReturn(new ExplorationTurnPage(List.of(turn),null,false));
        mvc.perform(get("/api/v1/explorations/"+id+"/turns")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.schemaVersion").value("1.3")).andExpect(jsonPath("$.items[0].response.summary").value("기존 요약"))
                .andExpect(jsonPath("$.items[0].response.board.candidates[0].reason").value("기존 이유"))
                .andExpect(jsonPath("$.items[0].response.grounding.places['p-895'].claims[0].tier").value("A"))
                .andExpect(jsonPath("$.items[0].response.grounding.verificationScope").value("STRUCTURAL_ONLY"))
                .andExpect(jsonPath("$.items[0].response.grounding.unverifiedConditionsStatus").value("NOT_REPORTED"))
                .andExpect(jsonPath("$.items[0].response.grounding.unverifiedConditions").isEmpty());
        places.add(PlaceProjection.hidden("p-895"));
        mvc.perform(get("/api/v1/explorations/"+id+"/turns")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].response.outcome").value("PROPOSAL"))
                .andExpect(jsonPath("$.items[0].response.summary").value("기존 요약"))
                .andExpect(jsonPath("$.items[0].response.board").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].response.proposal").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].response.grounding.places").isEmpty());
        places.add(publicPlace());
        var legacySource=new GroundingDetails.ReportedSource("e1","p-895","src-1","rev-1",null);
        var legacyClaim=new GroundingDetails.Claim("c1","POSITIVE","기존 이유",null,List.of(legacySource));
        var legacyGrounding=new GroundingDetails(Map.of("p-895",new GroundingDetails.Place(List.of(legacyClaim))),List.of(),null,null,List.of());
        var legacyResponse=new TurnResponse("COMPLETED","PROPOSAL","기존 요약",null,null,null,null,legacyGrounding);
        when(explorations.listTurns(eq(member),eq(id),eq(20),isNull())).thenReturn(new ExplorationTurnPage(List.of(new ExplorationTurn(turn.turnId(),turn.query(),turn.createdAt(),turn.runId(),legacyResponse,turn.orderedRefs(),turn.placeReasons(),null)),null,false));
        mvc.perform(get("/api/v1/explorations/"+id+"/turns")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].response.grounding.places['p-895'].claims[0].tier").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test void reportedEmptyConditionsRemainReportedInTurnResponse() {
        var grounding = new GroundingDetails(Map.of(), List.of(), null,
                GroundingDetails.ConditionStatus.REPORTED, List.of());
        var response = new TurnResponse("COMPLETED", "PROPOSAL", "summary", null, null, null, null, grounding);
        assertThat(response.grounding().unverifiedConditionsStatus()).isEqualTo(GroundingDetails.ConditionStatus.REPORTED);
        assertThat(response.grounding().unverifiedConditions()).isEmpty();
    }
}
