package com.yrootlab.onmaru.web.mapcollab.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PlannerCursorTests {
    private final MapCollabSessionRegistry registry = new MapCollabSessionRegistry(new ObjectMapper());
    private final UUID room = UUID.randomUUID();

    PlannerCursorTests() {
        registry.stopFlusher(); // advance the 80ms tick explicitly
    }

    private WebSocketSession join(UUID roomId, UUID member) {
        var session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(UUID.randomUUID().toString());
        when(session.isOpen()).thenReturn(true);
        registry.registerSession(new MapCollabSessionRegistry.SessionContext(
                session, roomId, member, "동행", Instant.now()));
        return session;
    }

    @Test
    void interruptedFrameRetiresOnlyTheFailedSocket() throws Exception {
        var failed=join(room,UUID.randomUUID());
        var other=join(room,UUID.randomUUID());
        doThrow(new IllegalStateException("partial write")).when(failed).sendMessage(any(TextMessage.class));
        registry.broadcastText(room,"first",null);
        registry.broadcastText(room,"second",null);
        verify(failed).sendMessage(any(TextMessage.class));
        verify(failed).close(org.springframework.web.socket.CloseStatus.SERVER_ERROR);
        verify(other,times(2)).sendMessage(any(TextMessage.class));
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "cursor.bench", matches = "true")
    void timedBatch() throws Exception {
        var live = new MapCollabSessionRegistry(new ObjectMapper());
        try {
            var tabs = new WebSocketSession[20];
            var sent = new java.util.concurrent.LinkedBlockingQueue<Long>();
            for (int i = 0; i < tabs.length; i++) {
                var tab = mock(WebSocketSession.class);
                when(tab.getId()).thenReturn(UUID.randomUUID().toString());
                when(tab.isOpen()).thenReturn(true);
                doAnswer(inv -> sent.add(System.nanoTime())).when(tab).sendMessage(any());
                live.registerSession(new MapCollabSessionRegistry.SessionContext(
                        tab, room, UUID.randomUUID(), "동행", Instant.now()));
                tabs[i] = tab;
            }
            long[] times = new long[100];
            for (int i = 0; i < times.length; i++) {
                long start = System.nanoTime();
                live.updateCursor(room, tabs[i % tabs.length], 35.0, 127.0);
                for (int j = 0; j < tabs.length; j++) {
                    times[i] = sent.poll(2, java.util.concurrent.TimeUnit.SECONDS) - start;
                }
            }
            java.util.Arrays.sort(times);
            System.out.println("cursor batch last send ms p50/p95 " + times[49]/1e6 + " " + times[94]/1e6);
        } finally {
            live.stopFlusher();
        }
    }

    @Test
    void twentyPeopleReceiveOneBatchAndOtherRoomGetsNothing() throws Exception {
        var other = join(UUID.randomUUID(), UUID.randomUUID());
        var sessions = new WebSocketSession[20];
        for (int i = 0; i < sessions.length; i++) {
            var tab = join(room, UUID.randomUUID());
            sessions[i] = tab;
            for (int j = 0; j < 100; j++) {
                registry.updateCursor(room, tab, 35.0, (double) j);
            }
        }
        registry.flushPendingCursors();
        var mapper = new ObjectMapper();
        for (var tab : sessions) {
            var captured = org.mockito.ArgumentCaptor.forClass(TextMessage.class);
            verify(tab).sendMessage(captured.capture());
            var list = mapper.readTree(captured.getValue().getPayload()).at("/payload/cursors");
            assertThat(list.size()).isEqualTo(20);
            list.forEach(item -> assertThat(item.get("lng").asDouble()).isEqualTo(99.0));
        }
        verify(other, never()).sendMessage(any());
    }

    @Test
    void movingWhileSendingAndClosingOldTabDoesNotLoseUpdates() {
        var id = UUID.randomUUID();
        var first = join(room, id);
        var second = join(room, id);
        join(room, UUID.randomUUID());
        registry.updateCursor(room, first, 35.0, 127.0);
        var batch = registry.drainCursors(room);
        registry.updateCursor(room, second, 36.0, 128.0);
        registry.updateCursor(room, first, null, null);
        assertThat(registry.unregisterSession(first)).isFalse();
        registry.updateCursor(room, first, 34.0, 126.0);
        assertThat(batch.get(id).lat()).isEqualTo(35.0);
        assertThat(registry.drainCursors(room).get(id).lat()).isEqualTo(36.0);
        assertThat(registry.unregisterSession(second)).isTrue();
        assertThat(registry.drainCursors(room).get(id).lat()).isNull();
        assertThat(registry.isMemberOnline(room, id)).isFalse();
    }
}
