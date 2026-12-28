package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;
import static com.yrootlab.onmaru.web.planner.PlannerController.parseBody;

@RestController
@RequestMapping("/api/v1/trip-plans/{planId}/conversations")
class PlannerChat {
    @ExceptionHandler(Failure.class)
    org.springframework.http.ResponseEntity<?> error(Failure failure){return planner.error(failure);}
    private final PlannerController planner;
    private final PlannerAi ai;

    PlannerChat(PlannerController planner,PlannerAi ai){this.planner=planner;this.ai=ai;}

    @ModelAttribute
    void noCache(jakarta.servlet.http.HttpServletResponse response){response.setHeader("Cache-Control","private, no-store");}

    @GetMapping
    Object list(@PathVariable UUID planId,@RequestParam(required=false) UUID threadId,
                @RequestParam(defaultValue="9223372036854775807") long before) throws Exception {
        check(before>0,400,"INVALID_CURSOR");
        return planner.tx((q,u)->{
            q.plan(planId,u,false);
            var rows=q.rows("""
                SELECT json_build_object('cursor',id::text,'threadId',thread_id,'dayId',day_id,
                  'opId',op_id,'question',question,'response',response,'createdAt',created_at)
                FROM (SELECT *,row_number() OVER (PARTITION BY thread_id ORDER BY id DESC) AS rn
                  FROM planner_turns WHERE owner_id=? AND plan_id=? AND state='DONE'
                  AND (?::uuid IS NULL OR thread_id=?)) t
                WHERE id<? AND (?::uuid IS NOT NULL OR rn=1) ORDER BY id DESC LIMIT 21
                """,u,planId,threadId,threadId,before,threadId);
            var result=JSON.createObjectNode().putNull("nextCursor");
            if(rows.size()==21){rows.remove(20);result.set("nextCursor",rows.get(19).get("cursor"));}
            result.set("items",rows);
            return result;
        });
    }

    @PostMapping("/{threadId}/messages")
    Object message(@PathVariable UUID planId,@PathVariable UUID threadId,@RequestBody String input) throws Exception {
        check(ai.enabled,503,"AI_DISABLED");
        var b=parseBody(input);
        String question=b.path("question").asText("").strip();
        check(b.path("question").isTextual()&&!question.isBlank()&&question.length()<=500,400,"INVALID_QUESTION");
        var prompt=JSON.createObjectNode().put("question",question);
        var candidates=JSON.createArrayNode();
        var result=planner.tx((q,u)->{
            var plan=q.plan(planId,u,true);
            UUID day=id(b,"dayId");
            var command=new PlanWriter(q,u,b,"chat/"+threadId);
            q.update("UPDATE planner_turns SET state='FAILED' WHERE owner_id=? AND plan_id=? AND state='RUNNING' AND created_at<now()-interval '1 minute'",u,planId);
            var old=q.first("""
                SELECT json_build_object('same',fingerprint=?,'state',state,'response',response)
                FROM planner_turns WHERE owner_id=? AND plan_id=? AND op_id=?
                """,command.fingerprint,u,planId,command.op);
            if(!old.isMissingNode()){
                check(old.path("same").asBoolean(),409,"OP_MISMATCH");
                check("DONE".equals(old.path("state").asText()),409,
                    old.path("state").asText().equals("RUNNING")?"TURN_PENDING":"TURN_FAILED");
                return old.get("response");
            }
            q.first("SELECT to_json(id) FROM identity_members WHERE id=? FOR UPDATE",u);
            check(q.first("SELECT count(*) FROM planner_turns WHERE owner_id=? AND created_at>now()-interval '1 minute'",u).asInt()<6,429,"RATE_LIMIT");
            var page=q.read(plan);
            var visits=prompt.putArray("visits");
            var used=new HashSet<String>();
            for(var d:page.path("days"))if(day.equals(id(d,"dayId"))){
                prompt.set("date",d.get("date"));
                for(var stop:d.path("stops"))if(stop.path("placeId").isTextual()){
                    used.add(stop.get("placeId").asText());visits.add(stop.get("name"));
                }
            }
            check(prompt.has("date"),404,"DAY_NOT_FOUND");
            var safe=prompt.putArray("candidates");
            for(var item:PlannerSearch.catalog(q,b.path("search")).path("items")){
                if(!used.add(item.path("placeId").asText()))continue;
                candidates.add(item);
                safe.addObject().put("name",item.path("name").asText()).put("category",item.path("category").asText())
                    .put("address",item.path("address").asText());
                if(safe.size()==5)break;
            }
            check(!safe.isEmpty(),422,"NO_CANDIDATES");
            prompt.set("history",q.rows("""
                SELECT json_build_object('question',question,'answer',response->>'answer')
                FROM (SELECT * FROM planner_turns WHERE owner_id=? AND plan_id=? AND thread_id=? AND state='DONE'
                  ORDER BY id DESC LIMIT 6) previous ORDER BY id
                """,u,planId,threadId));
            q.update("""
                INSERT INTO planner_turns(owner_id,plan_id,thread_id,op_id,day_id,fingerprint,question,state)
                VALUES(?,?,?,?,?,?,?,'RUNNING')
                """,u,planId,threadId,command.op,day,command.fingerprint,question);
            return JSON.createObjectNode();
        });
        if(candidates.isEmpty())return result;
        UUID key=id(b,"opId");
        try{
            var reply=ai.chat(key,prompt);
            var response=JSON.createObjectNode().put("threadId",threadId.toString()).put("opId",key.toString())
                .put("dayId",b.get("dayId").asText()).put("answer",reply.get("answer").asText());
            var selected=response.putArray("items");
            var unique=new HashSet<Integer>();
            for(var index:reply.get("indices")){
                int i=index.asInt(-1);
                check(index.isInt()&&i>=0&&i<candidates.size()&&unique.add(i),502,"INVALID_PROPOSAL");
                selected.add(candidates.get(i));
            }
            return planner.tx((q,u)->{
                q.plan(planId,u,true);
                check(q.update("""
                    UPDATE planner_turns SET state='DONE',response=?::jsonb WHERE owner_id=? AND plan_id=?
                    AND op_id=? AND state='RUNNING' AND EXISTS(SELECT FROM trip_days d WHERE d.id=planner_turns.day_id)
                    """,response.toString(),u,planId,key)==1,409,"STALE_TURN");
                return response;
            });
        }catch(Exception failure){
            planner.tx((q,u)->{
                q.update("UPDATE planner_turns SET state='FAILED' WHERE owner_id=? AND plan_id=? AND op_id=? AND state='RUNNING'",u,planId,key);
                return JSON.createObjectNode();
            });
            throw failure;
        }
    }
}
