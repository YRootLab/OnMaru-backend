package com.yrootlab.onmaru.web.mapcollab.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.mapcollab.port.MemberProfilePort;
import com.yrootlab.onmaru.mapcollab.port.RoomRepository;
import com.yrootlab.onmaru.mapcollab.runtime.RoomRegistry;
import com.yrootlab.onmaru.persistence.mapcollab.RoomSessionStore;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.*;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.UUID;

import static org.mockito.Mockito.*;

class MapCollabHeartbeatTests {
    @Test
    void pongExtendsDeadlineButLatePongCannotResurrectTimedOutSession() throws Exception {
        var clock=mock(Clock.class);
        var handler=new MapCollabWebSocketHandler(new ObjectMapper(),mock(RoomRepository.class),
            mock(RoomRegistry.class),mock(MemberProfilePort.class),mock(MapCollabSessionRegistry.class),
            mock(RoomSessionStore.class),clock);
        var session=mock(WebSocketSession.class);
        var attrs=new HashMap<String,Object>();
        attrs.put("roomId",UUID.randomUUID());
        attrs.put("memberId",UUID.randomUUID());
        attrs.put("displayName","동행");
        when(session.getAttributes()).thenReturn(attrs);
        when(session.isOpen()).thenReturn(true);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        try{
            handler.afterConnectionEstablished(session);
            when(clock.instant()).thenReturn(Instant.ofEpochSecond(25));
            handler.checkHeartbeats();
            handler.handlePongMessage(session,new PongMessage());
            when(clock.instant()).thenReturn(Instant.ofEpochSecond(75));
            handler.checkHeartbeats();
            verify(session,times(2)).sendMessage(any(PingMessage.class));
            verify(session,never()).close(any(CloseStatus.class));
            when(clock.instant()).thenReturn(Instant.ofEpochSecond(100));
            handler.checkHeartbeats();
            handler.handlePongMessage(session,new PongMessage());
            handler.checkHeartbeats();
            verify(session).close(argThat(s->s.getCode()==1001));
            verify(session,times(2)).sendMessage(any(PingMessage.class));
        }finally{
            handler.stopHeartbeats();
        }
    }
}
