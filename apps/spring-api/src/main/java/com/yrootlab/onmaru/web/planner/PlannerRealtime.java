package com.yrootlab.onmaru.web.planner;

import com.yrootlab.onmaru.observability.planner.PlannerOperations;
import static com.yrootlab.onmaru.observability.planner.PlannerOperations.Event.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yrootlab.onmaru.persistence.planner.PlannerOutbox;
import com.yrootlab.onmaru.web.mapcollab.ws.MapCollabSessionRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPubSub;

import javax.sql.DataSource;
import java.net.URI;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.yrootlab.onmaru.web.planner.PlanDb.*;

@Component
public class PlannerRealtime {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(PlannerRealtime.class);
    private final Map<UUID,Set<WebSocketSession>> listeners=new ConcurrentHashMap<>();
    private final ObjectProvider<DataSource> source;
    private final MapCollabSessionRegistry sessions;
    private final PlannerOperations operations;
    private final String channel;
    private final URI redis;
    private volatile boolean closed;
    private volatile Jedis subscriber;
    private Thread thread;

    public PlannerRealtime(ObjectProvider<DataSource> source, MapCollabSessionRegistry sessions, PlannerOperations operations,
            @Value("${onmaru.planner.redis-url:}") String url,
            @Value("${onmaru.planner.channel:onmaru:planner:v1}") String channel){
        this.operations=operations;
        this.source=source;
        this.sessions=sessions;
        this.channel=channel;
        this.redis=url.isBlank()?null:URI.create(url);
    }

    private final String instance=UUID.randomUUID().toString();
    private final java.util.concurrent.ExecutorService cursorSender=new java.util.concurrent.ThreadPoolExecutor(
        1,1,0,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.ArrayBlockingQueue<>(16),
        Thread.ofVirtual().factory(),new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());

    private void forward(UUID room,String text){
        for(var group:listeners.entrySet()){
            if(group.getValue().stream().noneMatch(s->room.equals(s.getAttributes().get("roomId"))))continue;
            var packet=JSON.createObjectNode().put("sender",instance).put("planId",group.getKey().toString());
            packet.set("cursor",parse(text));
            long started=System.nanoTime();
            cursorSender.execute(()->{
                if(System.nanoTime()-started>150_000_000L){operations.record(CURSOR_DROP);return;}
                try(var client=new Jedis(redis)){client.publish(channel+":cursor",packet.toString());}
                catch(Exception ignored){operations.record(CURSOR_DROP);}
            });
        }
    }

    @PostConstruct void start(){
        operations.attach(()->listeners.values().stream().mapToInt(Set::size).sum(),listeners::size,redis!=null);
        if(redis==null) return;
        sessions.onCursorBatch(this::forward);
        thread=Thread.ofVirtual().start(()->{
            while(!closed){
                try(var client=new Jedis(redis)){
                    subscriber=client;
                    client.subscribe(new JedisPubSub(){
                        @Override public void onSubscribe(String topic,int count){if(count==2)operations.subscribed(true);}
                        @Override public void onMessage(String topic,String message){
                            try{
                                var msg=parse(message);
                                if(topic.equals(channel))deliver(msg);
                                else if(!instance.equals(msg.path("sender").asText()))
                                    deliverTo(id(msg,"planId"),msg.path("cursor"));
                            }
                            catch(Exception e){operations.record(DELIVERY_FAILURE);LOG.warn("planner_delivery_failed cause={}",e.getClass().getSimpleName());}
                        }
                    },channel,channel+":cursor");
                }catch(Exception e){
                    if(closed) return;
                    operations.subscribed(false);
                    operations.record(SUBSCRIBER_FAILURE);
                    LOG.warn("Planner relay disconnected, retrying");
                    try{ Thread.sleep(1000); }catch(InterruptedException stop){return;}
                }
            }
        });
    }

    @PreDestroy void stop(){
        closed=true;
        cursorSender.shutdownNow();
        if(thread!=null) thread.interrupt();
        if(subscriber!=null) subscriber.close();
    }

    private ObjectNode head(WebSocketSession s) throws SQLException {
        var attrs=s.getAttributes();
        try(var c=source.getObject().getConnection();var st=c.prepareStatement("""
            SELECT p.id,p.revision FROM onmaru.trip_plans p
            JOIN onmaru.map_rooms r ON r.id=p.room_id AND r.status='ACTIVE'
            JOIN onmaru.map_room_members m ON m.room_id=r.id
            WHERE p.room_id=? AND m.member_id=?
            """)){
            st.setObject(1,attrs.get("roomId"));st.setObject(2,attrs.get("memberId"));
            try(var rs=st.executeQuery()){
                if(!rs.next())return null;
                return JSON.createObjectNode().put("planId",rs.getString(1)).put("revision",rs.getLong(2));
            }
        }
    }

    public void connect(WebSocketSession s) throws Exception {
        var status=head(s);
        if(status==null){s.close();return;}
        UUID plan=id(status,"planId");
        var attrs=s.getAttributes();
        attrs.put("planId",plan);
        listeners.compute(plan,(k,v)->{
            if(v==null)v=ConcurrentHashMap.newKeySet();
            v.add(s);
            return v;
        });
        status.put("roomId",attrs.get("roomId").toString()).put("sessionId",attrs.get("dbSessionId").toString()).putNull("expiresAt");
        sessions.sendToSession(s,event("PLAN_READY",status));
    }

    public void disconnect(WebSocketSession s){
        if(s.getAttributes().get("planId") instanceof UUID plan)
            listeners.computeIfPresent(plan,(k,v)->{v.remove(s);return v.isEmpty()?null:v;});
    }

    private static ObjectNode event(String type,ObjectNode payload){
        var msg=JSON.createObjectNode().put("v",1).put("type",type);
        msg.set("payload",payload);
        return msg;
    }

    public void focus(WebSocketSession s,JsonNode body) throws Exception {
        UUID p=(UUID)s.getAttributes().get("planId");
        if(p==null||body==null||!p.toString().equals(body.path("planId").asText()))return;
        var f=body.path("focus");
        String surface=f.path("surface").asText();
        if(!Set.of("VISIT","DRAG","DAY","MAP","CLEAR").contains(surface))return;
        var clean=JSON.createObjectNode().put("surface",surface).putNull("dayId").putNull("stopId");
        if(!"CLEAR".equals(surface)){
            boolean visit=Set.of("VISIT","DRAG").contains(surface);
            try(var c=source.getObject().getConnection();var st=c.prepareStatement("""
                SELECT 1 FROM onmaru.trip_days d WHERE d.plan_id=? AND d.id=?
                AND (? OR EXISTS(SELECT FROM onmaru.trip_stops s WHERE s.day_id=d.id AND s.id=?))
                """)){
                UUID day=id(f,"dayId");
                UUID stop=visit?id(f,"stopId"):null;
                st.setObject(1,p); st.setObject(2,day);st.setBoolean(3,!visit);st.setObject(4,stop);
                try(var rs=st.executeQuery()){if(!rs.next())return;}
                clean.put("dayId",day.toString());
                if(visit)clean.put("stopId",stop.toString());
            }
        }
        if(head(s)==null){s.close();return;}
        var data=JSON.createObjectNode().put("planId",p.toString()).put("memberId",s.getAttributes().get("memberId").toString());
        data.set("focus",clean);
        publish(event("PLAN_FOCUS_CHANGED",data));
    }

    void notifyLease(UUID plan,UUID stop){
        try{
            publish(event("PLAN_LEASES_CHANGED",JSON.createObjectNode()
                .put("planId",plan.toString()).put("stopId",stop.toString())));
        }catch(Exception error){
            LOG.warn("Planner lease notification unavailable");
        }
    }

    private void deliver(JsonNode msg) throws Exception {
        deliverTo(id(msg.path("payload"),"planId"),msg);
    }

    private void deliverTo(UUID p,JsonNode msg) throws Exception {
        // Snapshot listeners first so a concurrent join cannot be rejected by an older membership read.
        var targets=List.copyOf(listeners.getOrDefault(p,Set.of()));
        if(targets.isEmpty())return;
        var members=new HashSet<UUID>();
        UUID room=null;
        try(var c=source.getObject().getConnection();var st=c.prepareStatement("""
            SELECT r.id,m.member_id FROM onmaru.trip_plans p
            JOIN onmaru.map_rooms r ON r.id=p.room_id AND r.status='ACTIVE'
            JOIN onmaru.map_room_members m ON m.room_id=r.id
            WHERE p.id=?
            """)){
            st.setObject(1,p);
            try(var rows=st.executeQuery()){
                while(rows.next()){
                    room=rows.getObject(1,UUID.class);
                    members.add(rows.getObject(2,UUID.class));
                }
            }
        }
        // Release the connection before writing to any socket. Never reuse membership across events.
        for(var s:targets){
            try{
                if(!s.isOpen()){disconnect(s);continue;}
                var attrs=s.getAttributes();
                if(room==null||!room.equals(attrs.get("roomId"))||!members.contains(attrs.get("memberId"))){
                    disconnect(s);
                    s.close();
                    continue;
                }
                if(!sessions.sendToSession(s,msg))operations.record(DELIVERY_FAILURE);
            }catch(Exception failure){
                operations.record(DELIVERY_FAILURE);
                LOG.warn("planner_socket_failed cause={}",failure.getClass().getSimpleName());
            }
        }
    }

    private void publish(ObjectNode msg) throws Exception {
        if(redis==null){deliver(msg);return;}
        try(var client=new Jedis(redis)){
            if(client.publish(channel,msg.toString())==0)throw new IllegalStateException("No relay subscriber");
        }
    }

    @Scheduled(fixedDelay=25000)
    public void heartbeat(){
        listeners.values().forEach(group->group.forEach(s->{
            try{
                var data=head(s);
                if(data==null){s.close();return;}
                sessions.sendToSession(s,event("PLAN_HEAD",data.put("serverTime",Instant.now().toString())));
            }catch(Exception e){LOG.warn("Planner head unavailable",e);}
        }));
    }

    @Scheduled(fixedDelayString="${onmaru.planner.poll-ms:250}")
    public void relay() throws Exception {
        var ds=source.getIfAvailable();
        if(ds==null)return;
        var outbox=new PlannerOutbox(ds);
        for(int i=0;i<32;i++){
            var lease=outbox.claim().orElse(null);
            if(lease==null)return;
            var v=lease.change();
            var data=JSON.createObjectNode().put("planId",v.planId().toString()).put("revision",v.revision())
                .put("opId",v.opId().toString()).put("kind",v.kind()).put("createdAt",v.createdAt().toString())
                .put("metaChanged",v.metaChanged());
            data.set("actorId",JSON.valueToTree(v.actorId()));
            data.set("changedDayIds",JSON.valueToTree(v.changedDayIds()));
            try {
                publish(event("PLAN_CHANGED",data));
            } catch(Exception failure) {
                operations.record(PUBLISH_RETRY);
                outbox.retry(lease);
                LOG.warn("Planner relay failed, retry scheduled (attempt {})",lease.attempt());
                return;
            }
            outbox.acknowledge(lease);
        }
    }
}
