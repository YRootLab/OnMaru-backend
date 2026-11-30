package com.yrootlab.onmaru.web.exploration;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.identity.lifecycle.*;
import com.yrootlab.onmaru.persistence.journey.diagnostics.JdbcJourneyDiagnosticStore;
import com.yrootlab.onmaru.web.common.idempotency.*;
import com.yrootlab.onmaru.journey.exploration.ExplorationActor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.servlet.http.Cookie;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.MediaType;

@SpringBootTest(classes=OnMaruApplication.class,properties="onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class JourneyReactionWebTests {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcJourneyDiagnosticStore store;
    @MockitoBean ExplorationActorResolver actors;
    final UUID exploration=UUID.randomUUID(),turn=UUID.randomUUID(),event=UUID.randomUUID();
    String path(){return "/api/v1/explorations/"+exploration+"/turns/"+turn+"/reactions";}
    String body(){return "{\"eventId\":\""+event+"\",\"type\":\"CARD_CLICK\"}";}
    @Test void csrfAndIdempotencyProtectReactionWriteAndRejectFreeText() throws Exception {
        when(actors.resolve(any(),any())).thenReturn(new ExplorationActorResolver.ResolvedExplorationActor(ExplorationActor.member(UUID.randomUUID()),null));
        mvc.perform(post(path()).contentType(MediaType.APPLICATION_JSON).content(body())).andExpect(status().isForbidden());
        var csrf=new Cookie("__Host-onmaru-csrf","csrf-token-0123456789");
        mvc.perform(post(path()).cookie(csrf).header("X-CSRF-TOKEN","csrf-token-0123456789").contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isBadRequest());
        var key=UUID.randomUUID().toString();
        for(int i=0;i<2;i++) mvc.perform(post(path()).cookie(csrf).header("X-CSRF-TOKEN","csrf-token-0123456789").header("Idempotency-Key",key)
                .contentType(MediaType.APPLICATION_JSON).content(body())).andExpect(status().isAccepted()).andExpect(jsonPath("$.accepted").value(true));
        verify(store,times(1)).react(any(),any(),any(),any(),any(),any());
        mvc.perform(post(path()).cookie(csrf).header("X-CSRF-TOKEN","csrf-token-0123456789").header("Idempotency-Key",key)
                .contentType(MediaType.APPLICATION_JSON).content(body().replace("CARD_CLICK","LIKE"))).andExpect(status().isConflict());
        mvc.perform(post(path()).cookie(csrf).header("X-CSRF-TOKEN","csrf-token-0123456789").header("Idempotency-Key",UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content(body().replace("}",",\"text\":\"private input\"}")))
                .andExpect(status().isBadRequest());
        verify(store,times(1)).react(any(),any(),any(),any(),any(),any());
        doThrow(new com.yrootlab.onmaru.journey.exploration.ExplorationNotFoundException()).when(store).assertCanReact(any(),any(),any(),any());
        mvc.perform(post(path()).cookie(csrf).header("X-CSRF-TOKEN","csrf-token-0123456789").header("Idempotency-Key",key)
                .contentType(MediaType.APPLICATION_JSON).content(body())).andExpect(status().isNotFound());
        verify(store,times(1)).react(any(),any(),any(),any(),any(),any());
    }
}
