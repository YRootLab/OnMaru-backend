package com.yrootlab.onmaru.observability.planner;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.concurrent.atomic.LongAdder;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;

@Component
public final class PlannerOperations {
    public enum Event { PUBLISH_RETRY, SUBSCRIBER_FAILURE, DELIVERY_FAILURE, CURSOR_DROP, SERVER_ERROR, CONFLICT }
    public record Status(String state, String subscriber, int localSockets, int localPlans,
                         Instant sampledAt, Long pending, Double oldestSeconds, Map<Event,Long> sinceStart) {}
    private record Sample(Instant time,long pending,double age) {}

    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(PlannerOperations.class);
    private final ObjectProvider<DataSource> data;
    private final EnumMap<Event,Counter> events=new EnumMap<>(Event.class);
    private final java.util.concurrent.ScheduledExecutorService sampler=
        Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("planner-monitor").factory());
    private final EnumMap<Event,LongAdder> totals=new EnumMap<>(Event.class);
    private volatile Sample last;
    private volatile String subscriber="LOCAL_ONLY";
    private volatile IntSupplier sockets=()->0, plans=()->0;
    private volatile long lastIncident;
    private volatile String previous="UNKNOWN";

    public PlannerOperations(ObjectProvider<DataSource> data, MeterRegistry registry){
        this.data=data;
        for(var e:Event.values())totals.put(e,new LongAdder());
        for(var e:Event.values())events.put(e,registry.counter("onmaru.planner.events","kind",e.name()));
        registry.gauge("onmaru.planner.ws.sessions",this,o->o.sockets.getAsInt());
        registry.gauge("onmaru.planner.ws.plans",this,o->o.plans.getAsInt());
        registry.gauge("onmaru.planner.redis.subscribed",this,o->"SUBSCRIBED".equals(o.subscriber)?1:0);
        registry.gauge("onmaru.planner.sample.valid",this,o->o.fresh(o.last)?1:0);
        registry.gauge("onmaru.planner.outbox.pending",this,o->{var s=o.last;return o.fresh(s)?s.pending():Double.NaN;});
        registry.gauge("onmaru.planner.outbox.oldest.seconds",this,o->{var s=o.last;return o.fresh(s)?s.age():Double.NaN;});
    }

    public void attach(IntSupplier sockets,IntSupplier plans,boolean distributed){
        this.sockets=sockets;
        this.plans=plans;
        subscriber=distributed?"CONNECTING":"LOCAL_ONLY";
    }

    public void subscribed(boolean ready){subscriber=ready?"SUBSCRIBED":"DISCONNECTED";}

    public void record(Event e){
        totals.get(e).increment();
        events.get(e).increment();
        if(e!=Event.CONFLICT && e!=Event.CURSOR_DROP)lastIncident=System.nanoTime();
    }

    @PostConstruct void start(){sampler.scheduleWithFixedDelay(this::sample,0,5,TimeUnit.SECONDS);}
    @PreDestroy void stop(){sampler.shutdownNow();}

    private boolean fresh(Sample s){return s!=null && s.time().isAfter(Instant.now().minusSeconds(20));}

    void sample(){
        try{
            var ds=data.getIfAvailable();
            if(ds==null){last=null;return;}
            try(var c=ds.getConnection();var st=c.prepareStatement("""
                SELECT count(*),coalesce(greatest(0,extract(epoch FROM now()-min(created_at))),0)
                FROM onmaru.trip_events WHERE published_at IS NULL
                """)){
                st.setQueryTimeout(2);
                try(var rs=st.executeQuery()){
                    rs.next();
                    last=new Sample(Instant.now(),rs.getLong(1),rs.getDouble(2));
                }
            }
        }catch(Exception failure){
            last=null;
            if(!"UNKNOWN".equals(previous))LOG.warn("planner_sample_failed cause={}",failure.getClass().getSimpleName());
        }finally{
            var status=status();
            if(!previous.equals(status.state())){
                LOG.info("planner_state previous={} state={} subscriber={} pending={} oldest_seconds={}",
                    previous,status.state(),subscriber,status.pending(),status.oldestSeconds());
                previous=status.state();
            }
        }
    }

    public Status status(){
        var s=last;
        boolean valid=fresh(s);
        String link=subscriber;
        long incident=lastIncident;
        boolean recent=incident!=0 && System.nanoTime()-incident<TimeUnit.MINUTES.toNanos(1);
        String state=!valid?"UNKNOWN":s.age()>=30?"CRITICAL":
            s.age()>=5||!"SUBSCRIBED".equals(link)||recent?"WARNING":"OK";
        var counts=new EnumMap<Event,Long>(Event.class);
        totals.forEach((key,counter)->counts.put(key,counter.sum()));
        return new Status(state,link,sockets.getAsInt(),plans.getAsInt(),s==null?null:s.time(),
            valid?s.pending():null,valid?s.age():null,counts);
    }
}
