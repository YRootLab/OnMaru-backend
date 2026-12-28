package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.yrootlab.onmaru.integration.ai.security.InternalAiOperationHeadersFactory.Operation;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

@Component
class PlannerDiaryWorker {
    private final ObjectProvider<DataSource> source;
    private final PlannerAi ai;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    PlannerDiaryWorker(ObjectProvider<DataSource> source,PlannerAi ai){
        this.source=source;
        this.ai=ai;
    }

    static void finish(PlanDb q,UUID key,String state,JsonNode result) throws Exception {
        q.update("""
            WITH done AS (
              UPDATE diary_jobs SET state=?,result=?::jsonb
              WHERE id=? AND state IN ('RUNNING','QUEUED') RETURNING owner_id,month_kst
            )
            UPDATE diary_months m SET reserved=reserved-1,used=used+?
            FROM done d WHERE m.owner_id=d.owner_id AND m.month_kst=d.month_kst
            """,state,result==null?null:result.toString(),key,state.equals("SUCCEEDED")?1:0);
    }

    @Scheduled(fixedDelay=2000)
    void poll() throws Exception {
        if(!ai.enabled)return;
        var data=source.getIfAvailable();
        if(data==null)return;
        UUID key;
        var places=JSON.createArrayNode();
        try(var c=data.getConnection()){
            c.setAutoCommit(false);
            var q=new PlanDb(c);
            var job=q.first("""
                SELECT json_build_object('id',j.id,'expired',j.expires_at<=now(),'days',v.snapshot->'days')
                FROM diary_jobs j JOIN trip_export_versions v USING(export_id,version)
                WHERE state='QUEUED' OR (state='RUNNING' AND expires_at<=now())
                ORDER BY expires_at LIMIT 1 FOR UPDATE OF j SKIP LOCKED
                """);
            if(job.isMissingNode()){c.commit();return;}
            key=id(job,"id");
            if(job.path("expired").asBoolean()){
                finish(q,key,"EXPIRED",null);
                c.commit();return;
            }
            for(var day:job.path("days"))for(var stop:day.path("stops"))
                if(stop.path("placeId").isTextual()) places.add(stop.path("name"));
            if(places.isEmpty()){
                finish(q,key,"FAILED",null);
                c.commit();return;
            }
            q.update("UPDATE diary_jobs SET state='RUNNING' WHERE id=?",key);
            c.commit();
        }
        var request=ai.request(Operation.DIARY,key,JSON.createObjectNode().set("places",places));
        client.sendAsync(request,HttpResponse.BodyHandlers.ofString()).whenComplete((res,error)->{
            JsonNode result=null;
            try{
                if(error==null&&res.statusCode()==200) result=JSON.readTree(res.body());
            }catch(Exception ignored){result=null;}
            try(var c=data.getConnection()){
                c.setAutoCommit(false);
                var q=new PlanDb(c);
                var locked=q.first("SELECT to_json(expires_at>now()) FROM diary_jobs WHERE id=? AND state='RUNNING' FOR UPDATE",key);
                if(locked.isMissingNode()){c.rollback();return;}
                if(!locked.asBoolean())finish(q,key,"EXPIRED",null);
                else{
                    result=store(q,key,result);
                    finish(q,key,result==null?"FAILED":"SUCCEEDED",result);
                }
                c.commit();
            }catch(Exception e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("diary completion failed {}",key);}
        });
    }

    static JsonNode store(PlanDb q,UUID key,JsonNode pages) throws Exception {
        if(pages==null||!pages.isArray()||pages.size()!=4)return null;
        var raw=new JsonNode[4];
        var descriptions=new String[4];
        for(int i=0;i<4;i++){
            if(!(pages.get(i) instanceof ObjectNode page))return null;
            raw[i]=page.remove("imageData");
            descriptions[i]=page.path("alt").asText("").strip();
            page.remove("alt");
        }
        if(validate(pages)==null)return null;
        for(int i=0;i<4;i++){
            var page=(ObjectNode)pages.get(i);
            page.put("imageSource","DEFAULT").put("alt","");
            if(raw[i]==null||!raw[i].isTextual()||raw[i].asText().length()>4194304
                ||descriptions[i].isBlank()||descriptions[i].length()>160)continue;
            byte[] data;
            try{data=Base64.getDecoder().decode(raw[i].asText());}catch(IllegalArgumentException bad){continue;}
            if(data.length<16)continue;
            String mime;
            if(Arrays.equals(Arrays.copyOf(data,8),new byte[]{-119,80,78,71,13,10,26,10}))mime="image/png";
            else if(data[0]==-1&&data[1]==-40&&data[2]==-1)mime="image/jpeg";
            else continue;
            q.update("INSERT INTO diary_art(job_id,page,mime,content) VALUES(?,?,?,?)",key,i+1,mime,data);
            page.put("imageUrl","/api/v1/me/diary-jobs/"+key+"/art/"+(i+1))
                .put("imageSource","GENERATED").put("alt",descriptions[i]);
        }
        return pages;
    }

    static JsonNode validate(JsonNode scenes){
        if(!scenes.isArray()||scenes.size()!=4)return null;
        for(var scene:scenes){
            String title=scene.path("title").asText("");
            String body=scene.path("body").asText("");
            if(scene.size()!=3||!scene.path("title").isTextual()||!scene.path("body").isTextual()
                ||title.isBlank()||title.length()>80||body.isBlank()||body.length()<500||body.length()>900
                ||(!DiaryIllustrations.approved(scene.path("imageUrl").asText())
                    &&!scene.path("imageUrl").asText().matches("https://[^/ ]+/.+")))return null;
        }
        return scenes;
    }
}
