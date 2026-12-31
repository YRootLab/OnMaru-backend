package com.yrootlab.onmaru.web.discovery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery.Place;
import com.yrootlab.onmaru.catalog.application.discoveryquery.DiscoveryQuery.Snapshot;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.persistence.catalog.discovery.JdbcDiscoveryReadStore;
import com.yrootlab.onmaru.web.common.cursor.CursorCodec;
import com.yrootlab.onmaru.web.common.cursor.CursorSigningKey;
import com.yrootlab.onmaru.web.common.error.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiscoveryControllerTests {
    private final Clock clock=Clock.fixed(Instant.parse("2026-10-09T00:00:00Z"),ZoneOffset.UTC);
    private final JdbcDiscoveryReadStore store=mock(JdbcDiscoveryReadStore.class);
    private final MemberLifecycleService members=mock(MemberLifecycleService.class);
    private final DiscoveryController controller=new DiscoveryController(store,
            new CursorCodec(new ObjectMapper(),CursorSigningKey.fromUtf8("a".repeat(40)),clock),members,clock);
    private final MockHttpServletRequest request=new MockHttpServletRequest();

    @Test void validationGuestNoStoreNotFoundAndUnavailable() {
        when(members.currentMember(null)).thenReturn(Optional.empty());
        var invalid=list("999",null,null);
        assertThat(invalid.getStatusCode().value()).isEqualTo(400);
        assertThat(((ApiErrorResponse)invalid.getBody()).code()).isEqualTo("VALIDATION_ERROR");
        assertThat(invalid.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(controller.place("invalid",null,request).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.topics(null,request).getStatusCode().value()).isEqualTo(503);
        assertThat(controller.topics(null,request).getHeaders().getFirst("Retry-After")).isEqualTo("30");

        var snapshot=snapshot();
        when(store.detail(any(),isNull())).thenReturn(snapshot);
        when(store.topics()).thenReturn(page(snapshot,0));
        var detail=controller.place("p-tourapi-1",null,request);
        assertThat(detail.getStatusCode().value()).isEqualTo(200);
        assertThat(detail.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(((Map<?,?>)detail.getBody()).get("savedByMe")).isEqualTo(false);
        assertThat(((Map<?,?>)controller.place("p-tourapi-2",null,request).getBody()).get("savedByMe")).isNull();
        assertThat(controller.place("p-tourapi-missing",null,request).getStatusCode().value()).isEqualTo(404);
        var topics=controller.topics(null,request);
        assertThat(((List<?>)((Map<?,?>)topics.getBody()).get("items"))).hasSize(6);
    }
    @Test void signedCursorBindsFilterAndExpiredRevisionReturns410() {
        when(members.currentMember(null)).thenReturn(Optional.empty());
        when(store.page(isNull(),isNull(),any(),isNull())).thenReturn(page(snapshot(),0));
        var first=list("1",null,null);
        assertThat(first.getStatusCode().value()).isEqualTo(200);
        var body=(Map<?,?>)first.getBody();
        assertThat(body.get("hasMore")).isEqualTo(true);
        String cursor=(String)body.get("nextCursor");
        assertThat(list("1",cursor,"11").getStatusCode().value()).isEqualTo(400);
        assertThat(((ApiErrorResponse)list("1",cursor,"11").getBody()).code()).isEqualTo("CURSOR_INVALID");
        assertThat(list("1",cursor+"x",null).getStatusCode().value()).isEqualTo(400);
        var expired=list("1",cursor,null);
        assertThat(expired.getStatusCode().value()).isEqualTo(410);
        assertThat(((ApiErrorResponse)expired.getBody()).code()).isEqualTo("CURSOR_EXPIRED");
        var retained=snapshot();
        when(store.page(any(UUID.class),isNull(),any(),any())).thenReturn(page(retained,1));
        var second=list("1",cursor,null);
        assertThat(second.getStatusCode().value()).isEqualTo(200);
        var firstItem=(Map<?,?>)((List<?>)body.get("items")).getFirst();
        var secondItem=(Map<?,?>)((List<?>)((Map<?,?>)second.getBody()).get("items")).getFirst();
        assertThat(secondItem.get("placeId")).isNotEqualTo(firstItem.get("placeId"));
    }
    @Test void unexpectedFailureUsesNoStoreInternalError() {
        when(members.currentMember(null)).thenReturn(Optional.empty());
        when(store.topics()).thenThrow(new NullPointerException("internal detail"));
        var response=controller.topics(null,request);
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(((ApiErrorResponse)response.getBody()).code()).isEqualTo("INTERNAL_ERROR");
        assertThat(((ApiErrorResponse)response.getBody()).message()).doesNotContain("internal detail");
    }
    @Test void anonymousUnfilteredFirstPageAndTopicsUseShortTtlCacheAndRefreshOnExpiry() {
        var now=new AtomicReference<>(Instant.parse("2026-10-09T00:00:00Z"));
        var mutableClock=new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        var localStore=mock(JdbcDiscoveryReadStore.class);
        var localMembers=mock(MemberLifecycleService.class);
        when(localMembers.currentMember(null)).thenReturn(Optional.empty());
        var localController=new DiscoveryController(localStore,
                new CursorCodec(new ObjectMapper(),CursorSigningKey.fromUtf8("a".repeat(40)),mutableClock),localMembers,mutableClock);

        var rev1=snapshot();
        var rev2=snapshot();
        when(localStore.page(isNull(),isNull(),any(),isNull())).thenReturn(page(rev1,0),page(rev2,0));
        when(localStore.topics()).thenReturn(page(rev1,0),page(rev2,0));

        var p1=localController.places(null,null,null,null,null,null,null,null,null,"RELEVANCE","20",null,null,request);
        var p2=localController.places(null,null,null,null,null,null,null,null,null,"RELEVANCE","20",null,null,request);
        assertThat(p1.getStatusCode().value()).isEqualTo(200);
        assertThat(((Map<?,?>)p2.getBody()).get("catalogRevision")).isEqualTo(rev1.revision().toString());
        verify(localStore,times(1)).page(isNull(),isNull(),any(),isNull());

        var t1=localController.topics(null,request);
        var t2=localController.topics(null,request);
        assertThat(t1.getStatusCode().value()).isEqualTo(200);
        assertThat(((Map<?,?>)t2.getBody()).get("catalogRevision")).isEqualTo(rev1.revision().toString());
        verify(localStore,times(1)).topics();

        now.set(now.get().plusSeconds(15));
        var p3=localController.places(null,null,null,null,null,null,null,null,null,"RELEVANCE","20",null,null,request);
        var t3=localController.topics(null,request);
        assertThat(((Map<?,?>)p3.getBody()).get("catalogRevision")).isEqualTo(rev2.revision().toString());
        assertThat(((Map<?,?>)t3.getBody()).get("catalogRevision")).isEqualTo(rev2.revision().toString());
        verify(localStore,times(2)).page(isNull(),isNull(),any(),isNull());
        verify(localStore,times(2)).topics();
    }
    @Test void sessionUsersFiltersAndCursorsBypassCacheAndNeverPolluteAnonymousCache() {
        when(members.currentMember(null)).thenReturn(Optional.empty());
        when(members.currentMember("session-token")).thenReturn(Optional.empty());
        var snap=snapshot();
        when(store.page(isNull(),isNull(),any(),isNull())).thenReturn(page(snap,0));
        when(store.topics()).thenReturn(page(snap,0));

        // Warm anonymous cache
        list("20",null,null);
        list("20",null,null);
        verify(store,times(1)).page(isNull(),isNull(),any(),isNull());

        // Session user bypasses places and topics cache every time
        controller.places(null,null,null,null,null,null,null,null,null,"RELEVANCE","20",null,"session-token",request);
        controller.places(null,null,null,null,null,null,null,null,null,"RELEVANCE","20",null,"session-token",request);
        verify(store,times(3)).page(isNull(),isNull(),any(),isNull());

        controller.topics(null,request);
        controller.topics("session-token",request);
        controller.topics("session-token",request);
        verify(store,times(3)).topics();

        // Filtered request bypasses cache every time
        list("20",null,"11");
        list("20",null,"11");
        verify(store,times(5)).page(isNull(),isNull(),any(),isNull());

        // Different sort or limit is isolated by cache key
        controller.places(null,null,null,null,null,null,null,null,null,"NAME","20",null,null,request);
        controller.places(null,null,null,null,null,null,null,null,null,"NAME","20",null,null,request);
        verify(store,times(6)).page(isNull(),isNull(),any(),isNull());
    }
    @Test void singleFlightCoalescesConcurrentAnonymousFirstPageLoads() throws Exception {
        when(members.currentMember(null)).thenReturn(Optional.empty());
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var calls=new AtomicInteger();
        var snap=snapshot();
        when(store.page(isNull(),isNull(),any(),isNull())).thenAnswer(invocation -> {
            calls.incrementAndGet();
            entered.countDown();
            release.await(5,TimeUnit.SECONDS);
            return page(snap,0);
        });

        var pool=Executors.newFixedThreadPool(2);
        try {
            var f1=pool.submit(() -> list("20",null,null));
            assertThat(entered.await(5,TimeUnit.SECONDS)).isTrue();
            var f2=pool.submit(() -> list("20",null,null));
            release.countDown();
            assertThat(f1.get(5,TimeUnit.SECONDS).getStatusCode().value()).isEqualTo(200);
            assertThat(f2.get(5,TimeUnit.SECONDS).getStatusCode().value()).isEqualTo(200);
            assertThat(calls.get()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
    @Test void boundedReadCacheEvictsOldestEntryWhenFull() {
        var now=new AtomicReference<>(Instant.parse("2026-10-09T00:00:00Z"));
        var mutableClock=new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        var cache=new DiscoveryReadCache<String,String>(mutableClock,Duration.ofSeconds(15),2);
        var loads=new AtomicInteger();
        cache.getOrLoad("k1",() -> { loads.incrementAndGet(); return "v1"; });
        now.set(now.get().plusSeconds(1));
        cache.getOrLoad("k2",() -> { loads.incrementAndGet(); return "v2"; });
        now.set(now.get().plusSeconds(1));
        cache.getOrLoad("k3",() -> { loads.incrementAndGet(); return "v3"; });
        assertThat(loads.get()).isEqualTo(3);

        // k2 and k3 remain cached; k1 was evicted
        assertThat(cache.getOrLoad("k2",() -> { loads.incrementAndGet(); return "v2-new"; })).isEqualTo("v2");
        assertThat(cache.getOrLoad("k3",() -> { loads.incrementAndGet(); return "v3-new"; })).isEqualTo("v3");
        assertThat(loads.get()).isEqualTo(3);
        assertThat(cache.getOrLoad("k1",() -> { loads.incrementAndGet(); return "v1-new"; })).isEqualTo("v1-new");
        assertThat(loads.get()).isEqualTo(4);
    }
    private org.springframework.http.ResponseEntity<?> list(String limit,String cursor,String region) {
        return controller.places(null,region,null,null,null,null,null,null,null,"RELEVANCE",limit,cursor,null,request);
    }
    private JdbcDiscoveryReadStore.Page page(Snapshot s,int i) {
        return new JdbcDiscoveryReadStore.Page(new Snapshot(s.revision(),s.countsAsOf(),List.of(s.places().get(i))),2,Map.of(),i==0,"key");
    }
    private Snapshot snapshot() {
        var first=new Place("p-tourapi-1",UUID.randomUUID(),"첫 장소","11","서울","CORE_TRADITIONAL_PLACE",null,null,null,null,
                "HS01","HS010100",null,false,0,true,false,List.of());
        var second=new Place("p-tourapi-2",UUID.randomUUID(),"둘째 장소","26","부산","CORE_TRADITIONAL_PLACE",null,null,null,null,
                "HS01","HS010100",null,false,0,false,false,List.of());
        return new Snapshot(UUID.randomUUID(),Instant.parse("2026-10-09T00:00:00Z"),List.of(first,second));
    }
}
