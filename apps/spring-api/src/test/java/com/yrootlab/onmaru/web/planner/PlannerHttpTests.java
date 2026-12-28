package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.*;
import com.yrootlab.onmaru.web.mapcollab.*;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.persistence.identity.JdbcIdentityStore;
import com.yrootlab.onmaru.web.mapcollab.ws.*;
import com.yrootlab.onmaru.config.CorsOriginPolicy;
import com.yrootlab.onmaru.mapcollab.port.MemberProfilePort;
import com.yrootlab.onmaru.mapcollab.runtime.*;
import com.yrootlab.onmaru.persistence.mapcollab.*;
import com.yrootlab.onmaru.identity.lifecycle.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import javax.sql.DataSource;
import java.sql.*;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes=PlannerHttpTests.Config.class, webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"onmaru.planner.kakao-key=isolated-test","onmaru.planner.ai-enabled=true","server.address=127.0.0.1","spring.flyway.enabled=false","spring.docker.compose.enabled=false"})
@EnabledIfEnvironmentVariable(named="PLANNER_TEST_PORT",matches="[0-9]+")
class PlannerHttpTests {
    @org.springframework.beans.factory.annotation.Autowired com.yrootlab.onmaru.observability.planner.PlannerOperations ops;
    static final UUID owner=UUID.randomUUID(),room=UUID.randomUUID(),peer=UUID.randomUUID();
    static final ObjectMapper mapper=new ObjectMapper();
    final HttpClient client=HttpClient.newHttpClient();
    @Value("${local.server.port}") int port;
    static Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:postgresql://127.0.0.1:"+System.getenv("PLANNER_TEST_PORT")+"/postgres",
            "planner",System.getenv("PLANNER_TEST_KEY"));
    }

    @Configuration
    @EnableAutoConfiguration
    @org.springframework.scheduling.annotation.EnableScheduling
    @Import({com.yrootlab.onmaru.observability.planner.PlannerOperations.class,DiaryIllustrations.class,PlannerChat.class,PlannerAi.class,com.yrootlab.onmaru.config.secrets.FakeSecretProvider.class,MapCollabConfiguration.class,MapRoomController.class,com.yrootlab.onmaru.security.web.CsrfProtectionFilter.class,com.yrootlab.onmaru.security.web.CsrfTokenService.class,PlannerController.class,PlannerRealtime.class,MapCollabSessionRegistry.class,MapCollabHandshakeInterceptor.class,
        MapCollabWebSocketHandler.class,MapCollabWebSocketConfiguration.class,JdbcRoomRepository.class,JdbcRoomSessionStore.class})
    static class Config {
        @Bean java.time.Clock clock(){return java.time.Clock.systemUTC();}
        @Bean PlannerExternal kakao() throws Exception {
            var transport=mock(HttpClient.class);
            @SuppressWarnings("unchecked")
            HttpResponse<String> response=mock(HttpResponse.class);
            when(response.statusCode()).thenReturn(200);
            when(response.body()).thenReturn("""
                {"meta":{"is_end":true},"documents":[{"place_name":"계약 검증용","category_name":"음식점","address_name":"테스트","place_url":"http://place.map.kakao.com/123","x":"127","y":"35"}]}
                """);
            when(transport.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);
            return new PlannerExternal(transport);
        }
        @Bean ObjectMapper json(){return mapper;}
        @Bean MemberProfilePort profiles(){return mock(MemberProfilePort.class);}
        @Bean CorsOriginPolicy origins(){
            var policy=mock(CorsOriginPolicy.class);
            when(policy.allows("https://test.local")).thenReturn(true);
            when(policy.allows(matches("https://127[.]0[.]0[.]1:[0-9]+"))).thenReturn(true);
            return policy;
        }
        @Bean com.yrootlab.onmaru.mapcollab.port.PlaceCatalogPort catalog(){
            return key->Optional.of(new com.yrootlab.onmaru.mapcollab.port.CatalogPlaceInfo(key,"검증 장소",35.8,127.15));
        }
        @Bean DataSource dataSource() throws SQLException {
            var ds=new com.zaxxer.hikari.HikariDataSource();
            ds.setJdbcUrl("jdbc:postgresql://127.0.0.1:"+System.getenv("PLANNER_TEST_PORT")+"/postgres");
            ds.setUsername("planner");
            ds.setPassword(System.getenv("PLANNER_TEST_KEY"));
            ds.setMaximumPoolSize(12);
            return ds;
        }
        @Bean MemberLifecycleService accounts(DataSource dataSource,java.time.Clock clock){
            if(System.getenv("PLANNER_DOCKER_REDIS")!=null)
                return new MemberLifecycleService(new JdbcIdentityStore(dataSource),new TokenHasher("test-only"),clock);
            var svc=mock(MemberLifecycleService.class);
            when(svc.currentMember("owner")).thenReturn(Optional.of(new MemberSummary(owner,"A",null,null,true)));
            when(svc.currentMember("peer")).thenReturn(Optional.of(new MemberSummary(peer,"B",null,null,true)));
            return svc;
        }
    }

    private final Set<String> recorded=ConcurrentHashMap.newKeySet();
    private void record(String method,String path,HttpResponse<String> r) throws Exception {
        String dir=System.getenv("PLANNER_TEST_RESPONSES");
        if(dir==null||r.statusCode()>=300)return;
        String key=method+" "+path.split("[?]")[0].replaceAll("[a-f0-9-]{36}","@")+" "+r.statusCode();
        if(recorded.add(key)){
            var row=mapper.createObjectNode().put("key",key);
            if(!r.body().isBlank())row.set("body",mapper.readTree(r.body()));
            java.nio.file.Files.writeString(java.nio.file.Path.of(dir,UUID.randomUUID()+".json"),row.toString());
        }
    }

    JsonNode call(String path,String body,int expected,String who) throws Exception {
        return request(body==null?"GET":"POST",path,body,expected,who,null);
    }
    JsonNode request(String method,String path,String body,int expected,String who,JsonNode proof) throws Exception {
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path))
            .header("Cookie","__Host-onmaru-session="+who+"; __Host-onmaru-csrf=test-token").header("X-CSRF-TOKEN","test-token").header("Origin","https://test.local").timeout(java.time.Duration.ofSeconds(10));
        if(proof!=null)b.header("X-Plan-Session",proof.path("sessionId").asText()).header("X-Plan-Lease",proof.path("leaseId").asText());
        b.header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));
        var r=client.send(b.build(),HttpResponse.BodyHandlers.ofString());
        record(method,path,r);
        if(path.startsWith("planner/places/"))assertEquals("private, no-store",r.headers().firstValue("Cache-Control").orElse(""));
        if(expected==0){
            assertTrue(r.statusCode()==200||r.statusCode()==409,r.body());
            return mapper.valueToTree(r.statusCode());
        }
        assertEquals(expected,r.statusCode(),r.body());
        if(expected==204)return mapper.createObjectNode();
        JsonNode json=mapper.readTree(r.body());
        return json.has("data")?json.path("data"):json;
    }

    String command(int rev,String versions,String operation){
        return """
            {"opId":"%s","baseRevision":%d,"expectedMetaVersion":1,"expectedDayVersions":{%s},
            "operations":[%s],"leaseProofs":[]}
            """.formatted(UUID.randomUUID(),rev,versions,operation);
    }

    JsonNode await(BlockingQueue<JsonNode> messages,String type,int revision) throws Exception {
        for(int i=0;i<12;i++){
            var msg=messages.poll(4,TimeUnit.SECONDS);
            assertNotNull(msg,"timeout "+type);
            if(type.equals(msg.path("type").asText()) && msg.at("/payload/revision").asInt()>=revision)return msg.path("payload");
        }
        throw new AssertionError(type);
    }

    @Value("${onmaru.planner.redis-url:}") String relay;
    int awaitLast(BlockingQueue<JsonNode> messages,int last) throws Exception {
        var revisions=new HashSet<Integer>();
        long deadline=System.nanoTime()+20_000_000_000L;
        while(System.nanoTime()<deadline&&revisions.size()<121){
            var msg=messages.poll(1,TimeUnit.SECONDS);
            if(msg!=null&&msg.path("type").asText().equals("PLAN_CHANGED")){
                int revision=msg.at("/payload/revision").asInt();
                if(revision>last-121&&revision<=last) revisions.add(revision);
            }
        }
        assertEquals(121,revisions.size());
        return Collections.max(revisions);
    }

    @Test void load() throws Exception {
        assertFalse(relay.isBlank());
        try(var node=new org.springframework.boot.builder.SpringApplicationBuilder(Config.class)
                    .run("--server.port=0","--onmaru.planner.ai-enabled=true","--server.address=127.0.0.1","--spring.flyway.enabled=false",
                        "--spring.docker.compose.enabled=false","--onmaru.planner.poll-ms=120000");
            var c=connect();var st=c.createStatement()){
            int peerPort=node.getEnvironment().getRequiredProperty("local.server.port",Integer.class);
            assertNotEquals(port,peerPort);
            st.execute("SET search_path=onmaru,pg_catalog");
            st.execute("INSERT INTO identity_members(id,status,created_at) VALUES ('"+owner+"','ACTIVE',now()),('"+peer+"','ACTIVE',now())");
            if(System.getenv("PLANNER_DOCKER_REDIS")!=null){
                var hash=new TokenHasher("test-only");
                var users=new HashMap<>(Map.of("peer",peer,"owner",owner));
                if("1".equals(System.getenv("PLANNER_VERIFY_SEARCH"))){
                    for(int i=2;i<120;i++){
                        UUID id=UUID.randomUUID();
                        st.execute("INSERT INTO identity_members(id,status,created_at) VALUES ('"+id+"','ACTIVE',now())");
                        users.put("guest"+i,id);
                    }
                }
                for(var entry:users.entrySet()){
                    try(var ps=c.prepareStatement("INSERT INTO identity_member_profiles(member_id,display_name,character_id,background_id,created_at,updated_at) VALUES(?,?,'CHARACTER_01','BACKGROUND_01',now(),now())")){
                        ps.setObject(1,entry.getValue());ps.setString(2,entry.getKey());ps.executeUpdate();
                    }
                    try(var ps=c.prepareStatement("INSERT INTO identity_sessions(token_hash,member_id,created_at,last_seen_at,absolute_expires_at) VALUES(?,?,now(),now(),now()+interval '3 hours')")){
                        ps.setString(1,hash.hash(entry.getKey()));ps.setObject(2,entry.getValue());ps.executeUpdate();
                    }
                }
            }
            var createdRoom=call("map-rooms","{}",201,"owner");
            UUID room=UUID.fromString(createdRoom.at("/room/id").asText());
            String base="map-rooms/"+room;
            call(base,null,200,"owner");
            call(base+"/snapshot",null,200,"owner");
            if(System.getenv("PLANNER_DOCKER_REDIS")!=null){
                UUID catalogId=UUID.randomUUID();
                st.execute("INSERT INTO catalog_place_identity(id,created_at) VALUES('"+catalogId+"',now())");
                st.execute("INSERT INTO catalog_place_public_ids(public_id,place_id,created_at) VALUES('p-check-1008','"+catalogId+"',now())");
                String pin=call(base+"/pins",mapper.createObjectNode().put("opId",UUID.randomUUID().toString()).put("placeId","p-check-1008").toString(),201,"owner").at("/pin/pinId").asText();
                request("DELETE",base+"/pins/"+pin+"?opId="+UUID.randomUUID(),null,200,"owner",null);
            }
            request("DELETE",base+"/invites/"+createdRoom.at("/invite/inviteId").asText(),null,204,"owner",null);
            String create="""
                {"opId":"%s","title":"전주","startDate":"2027-01-16","endDate":"2027-01-17","timeZone":"Asia/Seoul"}
                """.formatted(UUID.randomUUID());
            String route="map-rooms/"+room+"/trip-plans";
            var missing=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+route))
                .header("Cookie","__Host-onmaru-session=owner").POST(HttpRequest.BodyPublishers.ofString(create)).build();
            assertEquals(403,client.send(missing,HttpResponse.BodyHandlers.discarding()).statusCode());
            String plan=call(route,create,201,"owner").get("planId").asText();
            String path="trip-plans/"+plan;
            call(path,null,404,"peer");
            call("map-rooms/mine",null,200,"owner");
            call("me/trip-plans",null,200,"owner");
            call(route,null,200,"owner");
            call("planner/places/coverage?regionCode=45",null,200,"owner");
            var invitation=call("map-rooms/"+room+"/invites","{}",201,"owner");
            var join=mapper.createObjectNode().put("token",invitation.at("/invite/token").asText()).toString();
            assertFalse(call("map-rooms/joins",join,200,"peer").path("alreadyMember").asBoolean());
            assertTrue(call("map-rooms/joins",join,200,"peer").path("alreadyMember").asBoolean());
            String browserScript=System.getenv("PLANNER_BROWSER_SCRIPT");
            if(browserScript!=null){
                var chrome=new ProcessBuilder("node",browserScript,""+port,""+peerPort,room.toString())
                    .redirectErrorStream(true).start();
                if(!chrome.waitFor(25,TimeUnit.SECONDS)){chrome.destroyForcibly();fail("browser timeout");}
                String output=new String(chrome.getInputStream().readAllBytes());
                assertEquals(0,chrome.exitValue(),output);
                System.out.println(output);
            }
            var messages=new LinkedBlockingQueue<JsonNode>();
            var ws=client.newWebSocketBuilder().header("Origin","https://test.local")
                .header("Cookie","__Host-onmaru-session=peer")
                .buildAsync(URI.create("ws://127.0.0.1:"+peerPort+"/api/v1/map-rooms/"+room+"/ws?planner=1"),new WebSocket.Listener(){
                    final StringBuilder buffer=new StringBuilder();
                    public CompletionStage<?> onText(WebSocket socket,CharSequence text,boolean last){
                        buffer.append(text);
                        if(last){messages.add(PlanDb.parse(buffer.toString()));buffer.setLength(0);}
                        socket.request(1);
                        return null;
                    }
                }).join();
            var ready=await(messages,"PLAN_READY",0);
            assertEquals(plan,ready.path("planId").asText());
            var sender=client.newWebSocketBuilder().header("Origin","https://test.local")
                .header("Cookie","__Host-onmaru-session=owner")
                .buildAsync(URI.create("ws://127.0.0.1:"+port+"/api/v1/map-rooms/"+room+"/ws?planner=1"),new WebSocket.Listener(){}).join();
            var cursorTimes=new ArrayList<Long>();
            for(int i=0;i<24;i++){
                double lat=35.8+i*0.0001;
                long start=System.nanoTime();
                sender.sendText("{\"v\":1,\"type\":\"CURSOR\",\"payload\":{\"lat\":"+lat+",\"lng\":127.15}}",true).join();
                var cursor=await(messages,"CURSORS",0).at("/cursors/0");
                assertEquals(owner.toString(),cursor.path("memberId").asText());
                assertEquals(lat,cursor.path("lat").asDouble(),0.000001);
                cursorTimes.add(System.nanoTime()-start);
            }
            Collections.sort(cursorTimes);
            System.out.println("REMOTE CURSOR n=24 p95 ms "+cursorTimes.get(22)/1e6);
            assertTrue(ops.status().localSockets()>0);
            sender.sendClose(1000,"done").join();
            var days=call(path,null,200,"peer").get("days");
            String a=days.get(0).get("dayId").asText(), b=days.get(1).get("dayId").asText();
            String add=command(1,"\""+a+"\":1","""
               {"type":"addVisit","clientId":"%s","place":{"custom":{"name":"점심","kind":"FOOD","point":null}},
                "toDayId":"%s","anchor":{"afterStopId":null,"beforeStopId":null},"incomingLeg":null,"outgoingLeg":null,
                "stayMin":60,"fixedStartMin":720,"memo":null,"costKrw":10000}
               """.formatted(UUID.randomUUID(),a));
            var batch=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(add);
            var visits=batch.withArray("operations");
            var cafe=visits.addObject();
            cafe.setAll((com.fasterxml.jackson.databind.node.ObjectNode)visits.get(0).deepCopy());
            cafe.put("clientId",UUID.randomUUID().toString()).putNull("fixedStartMin");
            cafe.putObject("incomingLeg").put("mode","WALK").putNull("travelMin");
            var anchor=cafe.putObject("anchor").putNull("afterStopId").putNull("beforeStopId");
            anchor.put("afterClientId",UUID.randomUUID().toString());
            call(path+"/preview",batch.toString(),422,"owner");
            anchor.put("afterClientId",visits.get(0).get("clientId").asText());
            var walk=call(path+"/preview",batch.toString(),200,"owner");
            assertEquals(cafe.get("clientId"),walk.at("/days/0/visits/1/visitKey"));
            call(path+"/preview",add,200,"owner");
            assertTrue(call(path,null,200,"peer").at("/days/0/stops").isEmpty());
            var pool=Executors.newFixedThreadPool(12);
            var times=new ArrayList<Long>();
            try{
                var jobs=new ArrayList<Callable<Long>>();
                for(int i=0;i<120;i++){
                    boolean write=i%2==0;
                    jobs.add(()->{
                        long start=System.nanoTime();
                        if(write) assertEquals(2,call(path+"/commands",add,200,"owner").get("planRevision").asInt());
                        else call(path,null,200,"peer");
                        return System.nanoTime()-start;
                    });
                }
                for(var f:pool.invokeAll(jobs)) times.add(f.get());
            }finally{pool.shutdownNow();}
            Collections.sort(times);
            System.out.println("HTTP mixed requests n=120 threads=12 p50/p95/p99 ms "+times.get(59)/1e6+" "+times.get(113)/1e6+" "+times.get(118)/1e6);
            assertEquals(2,await(messages,"PLAN_CHANGED",2).path("revision").asInt());
            var stops=call(path,null,200,"peer").at("/days/0/stops");
            assertEquals(1,stops.size());
            String stop=stops.get(0).get("stopId").asText();
            String move=command(2,"\""+a+"\":2,\""+b+"\":1","""
                {"type":"moveVisit","stopId":"%s","expectedStopVersion":1,"fromDayId":"%s","toDayId":"%s",
                "anchor":{"afterStopId":null,"beforeStopId":null},"incomingLeg":null,"outgoingLeg":null,
                "bridgeLeg":null,"fixedStartMin":700}
                """.formatted(stop,a,b));
            call(path+"/commands",withFixedStart(move,1430),422,"peer");
            call(path+"/commands",move,200,"peer");
            call(path+"/commands",withFixedStart(move,690),409,"peer");
            assertEquals(stop,call(path,null,200,"owner").at("/days/1/stops/0/stopId").asText());
            assertEquals(3,await(messages,"PLAN_CHANGED",3).path("revision").asInt());
            var lease=mapper.createObjectNode().put("sessionId",ready.path("sessionId").asText()).put("leaseId",UUID.randomUUID().toString());
            var leased=call(path+"/stops/"+stop+"/lease",lease.toString(),200,"peer");
            assertEquals(stop,leased.path("stopId").asText());
            assertEquals(stop,await(messages,"PLAN_LEASES_CHANGED",0).path("stopId").asText());
            call(path+"/review?revision=3",null,200,"peer");
            call(path+"/leases",null,200,"peer");
            request("PUT",path+"/stops/"+stop+"/lease",lease.toString(),200,"peer",null);
            request("DELETE",path+"/stops/"+stop+"/lease",null,204,"peer",lease);
            String export="""
                {"opId":"%s","planId":"%s","expectedRevision":3,"replaceExportId":null,"expectedExportVersion":null}
                """.formatted(UUID.randomUUID(),plan);
            String target="map-rooms/"+room+"/trip-plan-exports";
            var saved=call(target,export,200,"peer");
            assertEquals(saved,call(target,export,200,"peer"));
            String detail="me/trip-plan-exports/"+saved.get("exportId").asText();
            call(detail,null,404,"owner");
            assertEquals(1,call("me/trip-plan-exports",null,200,"peer").get("items").size());
            assertEquals(stop,call(detail,null,200,"peer").at("/snapshot/days/1/stops/0/stopId").asText());
            String diary="{\"opId\":\""+UUID.randomUUID()+"\",\"version\":1}";
            var job=call(detail+"/diaries",diary,202,"peer");
            assertEquals(2,job.path("remaining").asInt());
            assertEquals(job,call(detail+"/diaries",diary,202,"peer"));
            String jobPath="me/diary-jobs/"+job.path("jobId").asText();
            call(jobPath,null,404,"owner");
            try(var conn=connect()){
                conn.setAutoCommit(false);
                var db=new PlanDb(conn);
                for(int i=0;i<2;i++)PlannerDiaryWorker.finish(db,UUID.fromString(job.path("jobId").asText()),"FAILED",null);
                conn.commit();
            }
            assertEquals(3,call(jobPath,null,200,"peer").path("remaining").asInt());
            var local=call("planner/places/kakao/search","{\"query\":\"전주\",\"page\":1}",200,"peer");
            assertEquals(4,local.at("/items/0").size());
            assertFalse(local.at("/items/0").has("x"));

            assertEquals(3,call(path+"/changes?after=0",null,200,"owner").path("items").size());
            if(Boolean.parseBoolean(System.getenv("PLANNER_FULL"))) {
                var grid=call("planner/places/overview?level=4",null,200,"owner"); var counts=grid.path("cells");
                assertEquals(131,counts.size(),grid.toString());
                String query="""
                    {"page":1,"category":"FOOD","scope":{"type":"NEARBY","lat":35.81,"lng":127.15,"radiusM":500}}
                    """;
                var places=call("planner/places/catalog/search",query,200,"owner").get("items");
                assertEquals(10,places.size());
                int runs=Integer.parseInt(System.getenv().getOrDefault("PLANNER_SEARCH_RUNS","0"));
                if(runs>0){
                    for(String keyword:List.of("카페","서울","비빔밥","한옥마을","없는장소xyz","전주","NEARBY")){
                        String input=keyword.equals("NEARBY")?query:
                            mapper.createObjectNode().put("page",1).put("query",keyword).toString();
                        var timesMs=new ArrayList<Long>();
                        var expected=call("planner/places/catalog/search",input,200,"owner");
                        for(int round=0;round<runs;round++){
                            long startNs=System.nanoTime();
                            var found=call("planner/places/catalog/search",input,200,"owner");
                            timesMs.add(System.nanoTime()-startNs);
                            assertEquals(expected,found);
                        }
                        Collections.sort(timesMs);
                        System.out.println("SEARCH "+keyword+" n="+runs+" hash="+expected.findValuesAsText("placeId").hashCode()+" hits="+expected.path("items").size()
                            +" p50/p95 ms="+timesMs.get((runs-1)/2)/1e6+" "+timesMs.get((int)Math.ceil(.95*runs)-1)/1e6);
                    }
                }
                if(runs>0)verifyRankedPages(c);
                var suggestions=call(path+"/suggestions","{\"dayId\":\""+a+"\",\"search\":"+query+"}",200,"owner");
                assertEquals(5,suggestions.path("items").size());
                if(System.getenv("AI_TEST_PORT")!=null){
                    String thread=UUID.randomUUID().toString();
                    String messagesUrl=path+"/conversations/"+thread+"/messages";
                    var turn=mapper.createObjectNode().put("dayId",a).put("opId",UUID.randomUUID().toString()).put("question","추천해 줘");
                    turn.set("search",mapper.readTree(query));
                    var reply=call(messagesUrl,turn.toString(),200,"owner");
                    assertEquals(reply,call(messagesUrl,turn.toString(),200,"owner"));
                    assertEquals(1,reply.path("items").size());
                    assertEquals(places.get(1),reply.at("/items/0"));
                    turn.put("question","이어서 추천");
                    call(messagesUrl,turn.toString(),409,"owner");
                    turn.put("opId",UUID.randomUUID().toString());
                    call(messagesUrl,turn.toString(),200,"owner");
                    call(path+"/conversations?before=0",null,400,"owner");
                    assertEquals(1,call(path+"/conversations",null,200,"owner").path("items").size());
                    assertEquals(2,call(path+"/conversations?threadId="+thread,null,200,"owner").path("items").size());
                    assertTrue(call(path+"/conversations?threadId="+thread,null,200,"peer").path("items").isEmpty());
                    places=reply.path("items");
                }
                String chosen=command(3,"\""+a+"\":3","""
                    {"type":"addVisit","clientId":"%s","place":{"placeId":"%s","catalogRevisionId":"%s"},
                     "toDayId":"%s","anchor":{"afterStopId":null,"beforeStopId":null},"incomingLeg":null,"outgoingLeg":null,
                     "stayMin":45,"fixedStartMin":600,"memo":null,"costKrw":null}
                    """.formatted(UUID.randomUUID(),places.get(0).path("placeId").asText(),places.get(0).path("catalogRevisionId").asText(),a));
                call(path+"/commands",chosen,200,"owner");
                assertEquals(places.get(0).path("name"),call(path,null,200,"peer").at("/days/0/stops/0/name"));
                if(System.getenv("AI_TEST_PORT")!=null){
                    var snapshot=call(target,export.replace(":3,",":4,"),200,"owner");
                    var created=call("me/trip-plan-exports/"+snapshot.get("exportId").asText()+"/diaries",diary,202,"owner");
                    new PlannerDiaryWorker(node.getBeanProvider(DataSource.class),node.getBean(PlannerAi.class)).poll();
                    JsonNode done=null;
                    for(int i=0;i<50;i++){
                        Thread.sleep(100);
                        done=call("me/diary-jobs/"+created.path("jobId").asText(),null,200,"owner");
                        if(!"RUNNING".equals(done.path("state").asText()))break;
                    }
                    assertEquals("SUCCEEDED",done.path("state").asText(),done.toString());
                    assertEquals(4,done.path("result").size());
                    assertEquals(3,done.at("/result/0/body").asText().split("\n\n").length);
                    assertEquals("DEFAULT",done.at("/result/2/imageSource").asText());
                    var fallback=done.at("/result/2/imageUrl").asText();
                    assertTrue(DiaryIllustrations.approved(fallback));
                    for(var theme:DiaryIllustrations.THEMES){
                        var pic=client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+
                            DiaryIllustrations.PREFIX+theme)).build(),HttpResponse.BodyHandlers.ofByteArray());
                        assertEquals(200,pic.statusCode());
                        String sampleDir=System.getenv("PLANNER_TEST_RESPONSES");
                        if(sampleDir!=null){
                            var entry=mapper.createObjectNode().put("key","GET planner/illustrations/v1/@ 200")
                                .put("mime",pic.headers().firstValue("Content-Type").orElse("")).put("bytes",pic.body().length);
                            java.nio.file.Files.writeString(java.nio.file.Path.of(sampleDir,theme+".json"),entry.toString());
                        }
                        assertTrue(pic.headers().firstValue("Cache-Control").orElse("").contains("immutable"));
                        assertEquals(-119,pic.body()[0]);
                    }
                    for(int n:new int[]{0,1,3}){
                        var page=done.path("result").get(n);
                        assertEquals("GENERATED",page.path("imageSource").asText());
                        assertFalse(page.has("imageData"));
                        String image=page.path("imageUrl").asText();
                        for(String actor:new String[]{"owner","peer"}){
                            var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+image))
                                .header("Cookie","__Host-onmaru-session="+actor).build();
                            var pic=client.send(req,HttpResponse.BodyHandlers.ofByteArray());
                            assertEquals(actor.equals("owner")?200:404,pic.statusCode());
                            if(actor.equals("owner")){
                                assertEquals("image/png",pic.headers().firstValue("Content-Type").orElse(""));
                                assertEquals(-119,pic.body()[0]);
                                String dir=System.getenv("PLANNER_TEST_RESPONSES");
                                if(dir!=null){
                                    var sample=mapper.createObjectNode().put("key","GET me/diary-jobs/@/art/@ 200")
                                        .put("mime","image/png").put("bytes",pic.body().length);
                                    java.nio.file.Files.writeString(java.nio.file.Path.of(dir,"art-"+n+".json"),sample.toString());
                                }
                            }
                        }
                    }
                    assertEquals(2,done.path("remaining").asInt());
                    System.out.println("AI signed chat + private history + save + 4 chapters OK");
                }
                System.out.println("NATIONAL 893199 -> overview -> nearby -> HTTP save -> peer read OK");
            }
            int revision=Boolean.parseBoolean(System.getenv("PLANNER_FULL"))?4:3;
            try(var writers=Executors.newFixedThreadPool(12)){
                c.setAutoCommit(false);
                st.execute("SELECT id FROM trip_plans WHERE id='"+plan+"' FOR UPDATE");
                var writes=new ArrayList<Future<Integer>>();
                for(int i=0;i<12;i++){
                    String change=command(revision,"","{\"type\":\"rename\",\"title\":\"여행 "+i+"\"}");
                    writes.add(writers.submit(()->call(path+"/commands",change,0,"owner").asInt()));
                }
                int waiting=0;
                long start=System.nanoTime();
                while(waiting<6&&System.nanoTime()-start<1_000_000_000L){
                    st.execute("SELECT pg_stat_clear_snapshot()");
                    try(var rs=st.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND query LIKE '%trip_plans%'")){
                        rs.next();waiting=rs.getInt(1);
                    }
                    Thread.sleep(5);
                }
                c.commit();
                assertTrue(waiting>0);
                int won=0;
                for(var write:writes)if(write.get()==200)won++;
                assertEquals(1,won);
                assertEquals(revision+1,call(path,null,200,"peer").at("/meta/planRevision").asInt());
                c.setAutoCommit(true);
                System.out.println("CONTENTION waiting="+waiting+" accepted="+won+" conflicts="+(12-won));
            }
            var latency=new ArrayList<Long>();
            var started=System.nanoTime();
            for(int i=0;i<120;i++){
                String input=command(revision+1+i,"","{\"type\":\"rename\",\"title\":\"여행 "+i+"\"}")
                    .replace("\"expectedMetaVersion\":1","\"expectedMetaVersion\":"+(2+i));
                long t=System.nanoTime();
                assertEquals(revision+2+i,call(path+"/commands",input,200,"owner").path("planRevision").asInt());
                latency.add(System.nanoTime()-t);
            }
            long writesDone=System.nanoTime();
            int last=revision+121;
            assertEquals(last,awaitLast(messages,last));
            assertEquals(last,call(path,null,200,"peer").at("/meta/planRevision").asInt());
            Collections.sort(latency);
            System.out.println("UNIQUE writes=120 p50/p95/p99 ms "+latency.get(59)/1e6+" "+latency.get(113)/1e6+" "+latency.get(118)/1e6+
                " totalMs="+(writesDone-started)/1e6+" peerVerifiedMs="+(System.nanoTime()-writesDone)/1e6);
            String container=System.getenv("PLANNER_DOCKER_REDIS");
            if(container!=null){
                assertTrue(container.matches("[0-9a-f]{64}"));
                assertEquals(0,new ProcessBuilder("docker","pause",container).start().waitFor());
                try{
                    String edit=rename(last,122);
                    call(path+"/commands",edit,200,"owner");
                    assertEquals(last+1,call(path+"/changes?after="+last,null,200,"peer").get("throughRevision").asInt());
                    Thread.sleep(3600);
                    try(var rs=st.executeQuery("SELECT count(*) FROM trip_events WHERE published_at IS NULL AND attempts>0")){
                        rs.next();assertTrue(rs.getInt(1)>0);
                    }
                }finally{
                    assertEquals(0,new ProcessBuilder("docker","unpause",container).start().waitFor());
                }
                long recovery=System.nanoTime();
                boolean ack=false;
                while(System.nanoTime()-recovery<45_000_000_000L){
                    try(var rs=st.executeQuery("SELECT published_at IS NOT NULL AND attempts>=2 FROM trip_events WHERE revision="+(last+1))){
                        rs.next();ack=rs.getBoolean(1);
                    }
                    if(ack)break;
                    Thread.sleep(100);
                }
                assertTrue(ack);
                assertTrue(ops.status().sinceStart().get(com.yrootlab.onmaru.observability.planner.PlannerOperations.Event.PUBLISH_RETRY)>0);
                System.out.println("REDIS outbox retry ACK ms="+(System.nanoTime()-recovery)/1e6);
                int seconds=Integer.parseInt(System.getenv().getOrDefault("PLANNER_SOAK_SECONDS","0"));
                long until=System.nanoTime()+seconds*1_000_000_000L;
                var samples=new ArrayList<Long>();
                var seen=new HashSet<Integer>();
                while(System.nanoTime()<until){
                    int n=samples.size();
                    long t=System.nanoTime();
                    call(path+"/commands",rename(last+1+n,123+n),200,"owner");
                    assertEquals(last+2+n,call(path,null,200,"peer").at("/meta/planRevision").asInt());
                    samples.add(System.nanoTime()-t);
                    // Bound queued JSON during a long run. Retain only distinct committed revisions.
                    for(JsonNode msg;(msg=messages.poll())!=null;){
                        if(!"PLAN_CHANGED".equals(msg.path("type").asText()))continue;
                        int r=msg.at("/payload/revision").asInt();
                        if(r>last+1 && r<=last+2+n)seen.add(r);
                    }
                    Thread.sleep(25);
                }
                if(!samples.isEmpty()){
                    int finalRevision=last+1+samples.size();
                    long limit=System.nanoTime()+30_000_000_000L;
                    while(seen.size()<samples.size()&&System.nanoTime()<limit){
                        var msg=messages.poll(1,TimeUnit.SECONDS);
                        if(msg!=null&&"PLAN_CHANGED".equals(msg.path("type").asText())){
                            int r=msg.at("/payload/revision").asInt();
                            if(r>last+1&&r<=finalRevision)seen.add(r);
                        }
                    }
                    assertEquals(samples.size(),seen.size());
                    Collections.sort(samples);
                    System.out.println("SOAK seconds="+seconds+" pairs="+samples.size()+" received="+seen.size()+" p95 ms="+samples.get((int)Math.ceil(.95*samples.size())-1)/1e6);
                }
                if("1".equals(System.getenv("PLANNER_VERIFY_SEARCH"))){
                    var sockets=new ArrayList<WebSocket>();
                    var inboxes=new ArrayList<BlockingQueue<JsonNode>>();
                    int next=last+1+samples.size();
                    try{
                        for(int i=0;i<20;i++){
                            String user=i==0?"owner":i==1?"peer":"guest"+i;
                            if(i>=2)call("map-rooms/joins",join,200,user);
                            var inbox=new LinkedBlockingQueue<JsonNode>();
                            inboxes.add(inbox);
                            sockets.add(openListener(i%2==0?port:peerPort,base,user,inbox));
                            assertEquals(plan,await(inbox,"PLAN_READY",0).path("planId").asText());
                        }
                        var fanout=new ArrayList<Long>();
                        for(int i=0;i<30;i++){
                            inboxes.forEach(Queue::clear);
                            long begin=System.nanoTime();
                            call(path+"/commands",rename(next+i,123+samples.size()+i),200,"owner");
                            for(var inbox:inboxes)assertEquals(next+i+1,await(inbox,"PLAN_CHANGED",next+i+1).path("revision").asInt());
                            fanout.add(System.nanoTime()-begin);
                        }
                        Collections.sort(fanout);
                        System.out.println("FANOUT 20 members x 30 all delivered p95 ms="+fanout.get(28)/1e6);
                        request("DELETE",base+"/members/me",null,204,"guest19",null);
                        inboxes.forEach(Queue::clear);
                        call(path+"/commands",rename(next+30,153+samples.size()),200,"owner");
                        for(int i=0;i<19;i++)await(inboxes.get(i),"PLAN_CHANGED",next+31);
                        Thread.sleep(500);
                        assertFalse(inboxes.get(19).stream().anyMatch(m->"PLAN_CHANGED".equals(m.path("type").asText())));
                    }finally{
                        closeListeners(sockets);
                    }
                    for(int i=2;i<19;i++)request("DELETE",base+"/members/me",null,204,"guest"+i,null);
                }
                String visit=path+"/stops/"+stop;
                call(visit+"/lease",lease.toString(),200,"peer");
                var memo=lease.deepCopy().put("text","입구에서 만나요").put("opId",UUID.randomUUID().toString()).put("expectedMemoVersion",0);
                request("PUT",visit+"/memo",memo.toString(),200,"peer",null);
                request("DELETE",base+"/members/me",null,204,"peer",null);
                call("map-rooms/joins",join,200,"peer");
                request("PUT",base+"/owner",mapper.createObjectNode().put("memberId",peer.toString()).toString(),204,"owner",null);
                request("DELETE",base+"/members/"+owner,null,204,"peer",null);
                call(path,null,404,"owner");
                request("DELETE",base,null,204,"peer",null);
                long deadline=System.nanoTime()+10_000_000_000L;
                while(true){
                    try(var rs=st.executeQuery("SELECT count(*) FROM trip_events WHERE published_at IS NULL")){
                        rs.next();if(rs.getInt(1)==0)break;
                    }
                    assertTrue(System.nanoTime()<deadline,"undrained outbox");
                    Thread.sleep(100);
                }
                if("1".equals(System.getenv("PLANNER_VERIFY_SEARCH")))multiRoom(peerPort,create);
                st.execute("UPDATE identity_sessions SET revoked_at=now() WHERE member_id='"+owner+"'");
                call(path,null,401,"owner");
            }
            if(container==null)ws.sendClose(1000,"done").join();
        }
    }

    private void verifyRankedPages(Connection db) throws Exception {
        for(String term:List.of("카페","서울","호텔","가가","한옥")){
            for(String category:List.of("ALL","CAFE","FOOD")){
                var expected=new ArrayList<String>();
                try(var ps=db.prepareStatement("""
                    SELECT public_id FROM onmaru.planner_catalog
                    WHERE active AND strpos(terms,?)>0 AND (?='ALL' OR category=?)
                    ORDER BY (category='HANOK') DESC,name,public_id LIMIT 31
                    """)){
                    ps.setString(1,term);
                    ps.setString(2,category);
                    ps.setString(3,category);
                    try(var result=ps.executeQuery()){
                        while(result.next())expected.add(result.getString(1));
                    }
                }
                for(int page=1;page<=3;page++){
                    var body=mapper.createObjectNode().put("query",term).put("page",page).put("category",category);
                    var response=call("planner/places/catalog/search",body.toString(),200,"owner");
                    assertEquals(expected.stream().skip((page-1)*10L).limit(10).toList(),response.findValuesAsText("placeId"));
                    assertEquals(page<3&&expected.size()>page*10,response.get("hasMore").asBoolean());
                }
            }
        }
        System.out.println("RANK HTTP 45 ordered pages and hasMore OK");
    }

    private void closeListeners(List<WebSocket> sockets){
        for(var socket:sockets){
            if(socket.isOutputClosed())continue;
            try{
                socket.sendClose(WebSocket.NORMAL_CLOSURE,"done").get(2,TimeUnit.SECONDS);
            }catch(InterruptedException e){
                Thread.currentThread().interrupt();
                socket.abort();
            }catch(ExecutionException|TimeoutException e){
                socket.abort();
            }
        }
    }

    WebSocket openListener(int port,String base,String user,BlockingQueue<JsonNode> inbox){
        var fanoutUri=URI.create("ws://127.0.0.1:"+port+"/api/v1/"+base+"/ws?planner=1");
        return client.newWebSocketBuilder().header("Origin","https://test.local")
            .header("Cookie","__Host-onmaru-session="+user)
            .buildAsync(fanoutUri,new WebSocket.Listener(){
                final StringBuilder buf=new StringBuilder();
                public CompletionStage<?> onText(WebSocket socket,CharSequence text,boolean end){
                    buf.append(text);
                    if(end){
                        // Joining 10 members can enqueue more than 12 presence frames before the first write.
                        var frame=PlanDb.parse(buf.toString());
                        if(Set.of("PLAN_READY","PLAN_CHANGED").contains(frame.path("type").asText()))inbox.add(frame);
                        buf.setLength(0);
                    }
                    socket.request(1);
                    return null;
                }
            }).join();
    }

    private void multiRoom(int peerPort,String template) throws Exception {
        var sockets=new ArrayList<WebSocket>();
        var jobs=new ArrayList<Callable<List<Long>>>();
        try(var pool=Executors.newFixedThreadPool(10)){
            for(int r=0;r<10;r++){
                int start=20+r*10;
                String roomOwner="guest"+start;
                String base="map-rooms/"+call("map-rooms","{}",201,roomOwner).at("/room/id").asText();
                String create=((com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree(template)).put("opId",UUID.randomUUID().toString()).toString();
                String plan=call(base+"/trip-plans",create,201,roomOwner).get("planId").asText();
                var invitation=call(base+"/invites","{}",201,roomOwner);
                var join=mapper.createObjectNode().put("token",invitation.at("/invite/token").asText()).toString();
                var queues=new ArrayList<BlockingQueue<JsonNode>>();
                for(int i=0;i<10;i++){
                    String user="guest"+(start+i);
                    if(i>0)call("map-rooms/joins",join,200,user);
                    var inbox=new LinkedBlockingQueue<JsonNode>();
                    queues.add(inbox);
                    sockets.add(openListener(i%2==0?port:peerPort,base,user,inbox));
                    assertEquals(plan,await(inbox,"PLAN_READY",0).path("planId").asText());
                }
                jobs.add(()->{
                    var times=new ArrayList<Long>();
                    for(int rev=1;rev<=10;rev++){
                        long t=System.nanoTime();
                        call("trip-plans/"+plan+"/commands",rename(rev,rev),200,roomOwner);
                        for(var inbox:queues){
                            var payload=await(inbox,"PLAN_CHANGED",rev+1);
                            assertEquals(plan,payload.path("planId").asText());
                            assertEquals(rev+1,payload.path("revision").asInt());
                        }
                        times.add(System.nanoTime()-t);
                    }
                    return times;
                });
            }
            var all=new ArrayList<Long>();
            for(var result:pool.invokeAll(jobs))all.addAll(result.get());
            Collections.sort(all);
            System.out.println("MULTI 10 rooms x 10 members x 10 changes p50/p95/p99 ms="+all.get(49)/1e6+" "+all.get(94)/1e6+" "+all.get(98)/1e6);
        }finally{
            closeListeners(sockets);
        }
    }

    private String withFixedStart(String body,int minutes) throws Exception {
        var command=mapper.readTree(body);
        ((com.fasterxml.jackson.databind.node.ObjectNode)command.at("/operations/0")).put("fixedStartMin",minutes);
        return command.toString();
    }

    String rename(int revision,int meta){
        return command(revision,"","{\"type\":\"rename\",\"title\":\"전주 "+revision+"\"}")
            .replace("\"expectedMetaVersion\":1","\"expectedMetaVersion\":"+meta);
    }
}
