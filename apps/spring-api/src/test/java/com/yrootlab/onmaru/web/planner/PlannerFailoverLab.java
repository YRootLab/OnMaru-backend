package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.persistence.planner.PlannerOutbox;
import org.springframework.boot.builder.SpringApplicationBuilder;
import javax.sql.DataSource;
import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Run only against the disposable DB created by docker_load.py. No test control HTTP endpoints. */
public final class PlannerFailoverLab {
    private static void worker(boolean autoRelay) throws Exception {
        // Use stdin to put a deterministic crash between claim commit and publish.
        try(var ctx=new SpringApplicationBuilder(PlannerHttpTests.Config.class).run(
                "--server.address=127.0.0.1","--server.port=0","--spring.flyway.enabled=false",
                "--spring.docker.compose.enabled=false","--onmaru.planner.poll-ms="+(autoRelay?250:3600000));
            var input=new BufferedReader(new InputStreamReader(System.in))){
            var relay=ctx.getBean(PlannerRealtime.class);
            System.out.println("LAB "+ctx.getEnvironment().getRequiredProperty("local.server.port"));
            for(String line;(line=input.readLine())!=null;){
                switch(line){
                    case "flush" -> relay.relay();
                    case "claim" -> {
                        var claim=new PlannerOutbox(ctx.getBean(DataSource.class)).claim().orElseThrow();
                        assertEquals(2,claim.change().revision());
                    }
                    case "resume" -> Thread.ofVirtual().start(()->{
                        while(ctx.isActive()){
                            try{relay.relay();Thread.sleep(250);}
                            catch(Exception failure){throw new IllegalStateException(failure);}
                        }
                    });
                    default -> throw new IllegalArgumentException();
                }
                System.out.println("LAB OK");
            }
        }
    }

    private static final class Node implements AutoCloseable {
        final Process child;
        final BlockingQueue<String> replies=new LinkedBlockingQueue<>();
        final int port;
        Node(boolean autoRelay) throws Exception {
            child=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                "-cp",System.getProperty("java.class.path"),PlannerFailoverLab.class.getName(),autoRelay?"auto":"worker")
                .redirectErrorStream(true).start();
            Thread.ofVirtual().start(()->{
                try(var reader=child.inputReader()){
                    for(String line;(line=reader.readLine())!=null;){
                        if(line.startsWith("LAB "))replies.add(line.substring(4));
                        if(line.contains("ERROR")||line.contains("Exception:"))System.err.println(line);
                    }
                }catch(IOException ignored){}
                replies.add("EXIT");
            });
            try{port=Integer.parseInt(replies.poll(60,TimeUnit.SECONDS));}
            catch(Exception e){child.destroyForcibly();throw e;}
        }
        void signal(String msg) throws Exception {
            var out=child.outputWriter();
            out.write(msg+"\n");out.flush();
            assertEquals("OK",replies.poll(10,TimeUnit.SECONDS));
        }
        void crash() throws Exception {
            child.destroyForcibly();
            assertTrue(child.waitFor(10,TimeUnit.SECONDS));
            assertNotEquals(0,child.exitValue());
        }
        public void close() {if(child.isAlive())child.destroyForcibly();}
    }

    private static void seed() throws Exception {
        try(var db=PlannerHttpTests.connect();var st=db.createStatement()){
            st.execute("SET search_path=onmaru,pg_catalog");
            for(String user:List.of("owner","peer")){
                var id=UUID.randomUUID();
                st.execute("INSERT INTO identity_members(id,status,created_at) VALUES ('"+id+"','ACTIVE',now())");
                st.execute("INSERT INTO identity_member_profiles(member_id,display_name,character_id,background_id,created_at,updated_at) VALUES ('"+id+"','"+user+"','CHARACTER_01','BACKGROUND_01',now(),now())");
                try(var ps=db.prepareStatement("INSERT INTO identity_sessions(token_hash,member_id,created_at,last_seen_at,absolute_expires_at) VALUES(?,?,now(),now(),now()+interval '1 hour')")){
                    ps.setString(1,new TokenHasher("test-only").hash(user));ps.setObject(2,id);ps.executeUpdate();
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if(!"1".equals(System.getenv("PLANNER_FORK_TEST")))throw new IllegalStateException("Use docker_load.py");
        if(args.length>0){worker(args[0].equals("auto"));return;}
        seed();
        var http=new PlannerHttpTests();
        try(var a=new Node(false);var b=new Node(false)){
            assertNotEquals(a.child.pid(),b.child.pid());
            http.port=a.port;
            String base="map-rooms/"+http.call("map-rooms","{}",201,"owner").at("/room/id").asText();
            String create="{\"opId\":\""+UUID.randomUUID()+"\",\"title\":\"전주\",\"startDate\":\"2027-01-16\",\"endDate\":\"2027-01-17\",\"timeZone\":\"Asia/Seoul\"}";
            String plan=http.call(base+"/trip-plans",create,201,"owner").get("planId").asText();
            String path="trip-plans/"+plan;
            String invite=http.call(base+"/invites","{}",201,"owner").at("/invite/token").asText();
            http.call("map-rooms/joins",PlannerHttpTests.mapper.createObjectNode().put("token",invite).toString(),200,"peer");
            a.signal("flush");
            var messages=new LinkedBlockingQueue<JsonNode>();
            var live=http.openListener(b.port,base,"peer",messages);
            assertEquals(plan,http.await(messages,"PLAN_READY",0).path("planId").asText());
            var stale=new LinkedBlockingQueue<JsonNode>();
            var lost=http.openListener(a.port,base,"owner",stale);
            http.await(stale,"PLAN_READY",0);
            String edit=http.rename(1,1);
            http.call(path+"/commands",edit,200,"owner");
            a.signal("claim");
            long start=System.nanoTime();
            a.crash();
            b.signal("resume");
            http.port=b.port;
            assertEquals(2,http.call(path+"/commands",edit,200,"owner").path("planRevision").asInt());
            assertEquals(3,http.call(path+"/commands",http.rename(2,2),200,"owner").path("planRevision").asInt());
            assertEquals(3,http.call(path,null,200,"peer").at("/meta/planRevision").asInt());
            assertEquals(2,http.call(path+"/changes?after=1",null,200,"peer").path("items").size());
            System.out.println("RECOVERY survivor HTTP + retry + changes ms="+(System.nanoTime()-start)/1e6);
            for(int rev=2;rev<=3;rev++){
                var event=messages.poll(40,TimeUnit.SECONDS);
                assertNotNull(event);
                assertEquals(rev,event.at("/payload/revision").asInt());
                assertEquals(plan,event.at("/payload/planId").asText());
            }
            System.out.println("RECOVERY ordered revisions 2,3 after lease ms="+(System.nanoTime()-start)/1e6);
            assertTrue(lost.isInputClosed());
            try(var replacement=new Node(true)){
                var reconnect=new LinkedBlockingQueue<JsonNode>();
                var restored=http.openListener(replacement.port,base,"owner",reconnect);
                assertEquals(3,http.await(reconnect,"PLAN_READY",3).path("revision").asInt());
                http.port=replacement.port;
                http.call(path+"/commands",http.rename(3,3),200,"owner");
                for(var inbox:List.of(messages,reconnect))assertEquals(4,http.await(inbox,"PLAN_CHANGED",4).path("revision").asInt());
                try(var db=PlannerHttpTests.connect();var st=db.prepareStatement("SELECT count(*),count(published_at),max(attempts) FILTER(WHERE revision=2) FROM onmaru.trip_events WHERE plan_id=?")){
                    st.setObject(1,UUID.fromString(plan));
                    for(int i=0;i<50;i++){
                        try(var rs=st.executeQuery()){
                            rs.next();assertEquals(4,rs.getInt(1));assertEquals(2,rs.getInt(3));
                            if(rs.getInt(2)==4)break;
                            if(i==49)fail("pending outbox");
                        }
                        Thread.sleep(100);
                    }
                }
                System.out.println("RECOVERY distinct JVMs, crash, replay, restart, revision 4, pending 0 OK");
                b.crash();
                long takeover=System.nanoTime();
                http.call(path+"/commands",http.rename(4,4),200,"owner");
                assertEquals(5,http.await(reconnect,"PLAN_CHANGED",5).path("revision").asInt());
                assertEquals(5,http.call(path,null,200,"peer").at("/meta/planRevision").asInt());
                assertTrue(live.isInputClosed());
                System.out.println("RECOVERY second crash, surviving scheduler revision 5 ms="+(System.nanoTime()-takeover)/1e6);
                restored.sendClose(1000,"done").join();
            }
        }
    }
}
