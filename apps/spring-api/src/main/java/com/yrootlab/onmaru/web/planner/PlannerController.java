package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import com.yrootlab.onmaru.identity.lifecycle.MemberLifecycleService;
import com.yrootlab.onmaru.observability.planner.PlannerOperations;
import com.yrootlab.onmaru.web.common.error.RequestIdFilter;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.time.format.DateTimeParseException;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

@RestController
@RequestMapping("/api/v1")
public class PlannerController {
    private final ObjectProvider<DataSource> source;
    @org.springframework.beans.factory.annotation.Autowired
    private PlannerRealtime realtime;
    @org.springframework.beans.factory.annotation.Autowired
    private PlannerOperations operations;
    private final PlannerExternal external;
    private final MemberLifecycleService members;
    private final HttpServletRequest request;

    public PlannerController(ObjectProvider<DataSource> source, MemberLifecycleService members,HttpServletRequest request, PlannerExternal external){
        this.external=external;
        this.source=source;this.members=members;this.request=request;
    }

    @ModelAttribute
    void privateResponse(HttpServletResponse response){
        response.setHeader("Cache-Control","private, no-store");
    }

    @ExceptionHandler(Failure.class)
    ResponseEntity<?> error(Failure f){
        var requestId=Objects.toString(request.getAttribute(RequestIdFilter.ATTRIBUTE),UUID.randomUUID().toString());
        if(f.status==409)operations.record(PlannerOperations.Event.CONFLICT);
        if(f.status>=500){
            operations.record(PlannerOperations.Event.SERVER_ERROR);
            org.slf4j.LoggerFactory.getLogger(getClass()).error("planner_request_failed status={} code={} requestId={}",
                f.status,f.getMessage(),requestId);
        }
        var response=ResponseEntity.status(f.status);
        if(f.status==429 && f.getMessage().equals("RATE_LIMIT")) response.header("Retry-After","1");
        return response.body(Map.of("schemaVersion","1.2","code",f.getMessage(),
            "message",f.getMessage(),"requestId",requestId,"details",Map.of()));
    }

    interface Job {JsonNode run(PlanDb q,UUID user) throws Exception;}

    UUID authenticate(){
        String token=Arrays.stream(Optional.ofNullable(request.getCookies()).orElse(new Cookie[0]))
            .filter(c->c.getName().equals("__Host-onmaru-session")).map(Cookie::getValue)
            .findFirst().orElseThrow(()->new Failure(401,"LOGIN_REQUIRED"));
        return members.currentMember(token).orElseThrow(()->new Failure(401,"LOGIN_REQUIRED")).id();
    }

    Map<String,Object> tx(Job job) throws Exception {
        UUID user=authenticate();
        DataSource data=source.getIfAvailable();
        check(data!=null,503,"PLANNER_UNAVAILABLE");
        try(var c=data.getConnection()){
            c.setAutoCommit(false);
            try{
                if(request.getMethod().equals("GET")) c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                JsonNode result=job.run(new PlanDb(c),user);
                if(request.getRequestURI().endsWith("/preview")) c.rollback(); else c.commit();
                return Map.of("schemaVersion","1.2","data",JSON.convertValue(result,Object.class));
            }catch(Exception ex){c.rollback();throw ex;}
        }catch(IllegalArgumentException|DateTimeParseException e){throw new Failure(400,"INVALID_REQUEST");}
        catch(SQLException e){
            String state=String.valueOf(e.getSQLState());
            if(state.equals("23505")||state.startsWith("40")) throw new Failure(409,"VERSION_CONFLICT");
            if(state.startsWith("23")||state.startsWith("22")) throw new Failure(422,"INVALID_SCHEDULE");
            org.slf4j.LoggerFactory.getLogger(getClass()).error("Planner SQL state {}",state);
            throw new Failure(503,"PLANNER_UNAVAILABLE");
        }
    }

    static JsonNode parseBody(String text) throws Exception {
        check(text.length()<=262144,413,"PAYLOAD_TOO_LARGE");
        try{
            var b=JSON.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readTree(text);
            check(b.isObject(),400,"INVALID_REQUEST");
            return b;
        }catch(java.io.IOException ex){throw new Failure(400,"INVALID_REQUEST");}
    }

    @PostMapping("/map-rooms/{roomId}/trip-plans")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> create(@PathVariable UUID roomId,@RequestBody String body) throws Exception {
        return tx((q,u)->new PlanWriter(q,u,parseBody(body),"create").create(roomId));
    }

    @GetMapping("/map-rooms/{roomId}/trip-plans")
    public Map<String,Object> find(@PathVariable UUID roomId) throws Exception {
        return tx((q,u)->{
            var ref=q.first("""
                SELECT json_build_object('planId',p.id,'roomId',p.room_id,'planRevision',p.revision)
                FROM trip_plans p JOIN map_room_members m ON m.room_id=p.room_id JOIN map_rooms r ON r.id=p.room_id
                WHERE m.member_id=? AND p.room_id=? AND r.status='ACTIVE'
                """,u,roomId);
            check(!ref.isMissingNode(),404,"PLAN_NOT_FOUND");
            return ref;
        });
    }

    @PostMapping("/trip-plans/{planId}/commands")
    public Map<String,Object> edit(@PathVariable UUID planId,@RequestBody String body) throws Exception {
        return tx((q,u)->new PlanWriter(q,u,parseBody(body),"edit").edit(planId,false));
    }

    @PostMapping("/trip-plans/{planId}/preview")
    public Map<String,Object> preview(@PathVariable UUID planId,@RequestBody String body) throws Exception {
        return tx((q,u)->new PlanWriter(q,u,parseBody(body),"preview").edit(planId,true));
    }

    @GetMapping("/trip-plans/{planId}")
    public Map<String,Object> read(@PathVariable UUID planId,@RequestParam(required=false) UUID cursor,
            @RequestParam(required=false) UUID anchorDayId,@RequestParam(defaultValue="7") int limit) throws Exception {
        return tx((q,u)->{
            check(limit>=1 && limit<=7 && (cursor==null||anchorDayId==null),400,"INVALID_PAGE");
            var page=q.read(q.plan(planId,u,false));
            var days=page.get("days");
            UUID anchor=cursor!=null?cursor:anchorDayId;
            int i=0;
            while(i<days.size() && anchor!=null && !anchor.equals(id(days.get(i),"dayId"))) i++;
            check(i<days.size(),404,"DAY_NOT_FOUND");
            var window=page.putArray("days");
            while(window.size()<limit && i<days.size()) window.add(days.get(i++));
            page.put("nextCursor",i==days.size()?null:days.get(i).get("dayId").asText());
            return page;
        });
    }

    @GetMapping("/trip-plans/{planId}/changes")
    public Map<String,Object> changes(@PathVariable UUID planId,@RequestParam long after,
            @RequestParam(defaultValue="100") int limit) throws Exception {
        return tx((q,u)->{
            long rev=q.plan(planId,u,false).get("planRevision").asLong();
            check(limit>0 && limit<=100 && after>=0 && after<=rev,400,"INVALID_PAGE");
            var list=q.rows("""
                SELECT json_build_object('planId',plan_id,'revision',revision,'actorId',actor_id,'kind',kind,
                 'opId',op_id,'changedDayIds',changed_day_ids,'metaChanged',meta_changed,'createdAt',created_at)
                FROM trip_events WHERE plan_id=? AND revision>? ORDER BY revision LIMIT ?
                """,planId,after,limit);
            long through=list.isEmpty()?after:list.get(list.size()-1).get("revision").asLong();
            check(through==after+list.size() && (through==rev || list.size()==limit),410,"RESYNC_REQUIRED");
            ObjectNode result=JSON.createObjectNode().put("throughRevision",through).put("hasMore",through<rev);
            result.set("items",list);
            return result;
        });
    }

    static ObjectNode review(PlanDb q,UUID plan,UUID user,long revision,boolean lock) throws SQLException {
        var meta=q.plan(plan,user,lock);
        check(meta.get("planRevision").asLong()==revision,409,"VERSION_CONFLICT");
        var result=q.read(meta);
        result.remove(List.of("roomId","roomSeq","expiresAt"));
        var sums=result.putObject("totals");
        for(var d:result.get("summary")) d.get("totals").fields().forEachRemaining(e->{
            String k=e.getKey();
            if(e.getValue().isNull() || sums.path(k).isNull()) sums.putNull(k);
            else sums.put(k,sums.path(k).asLong()+e.getValue().asLong());
        });
        return result;
    }

    @GetMapping("/trip-plans/{planId}/review")
    public Map<String,Object> reviewPlan(@PathVariable UUID planId,@RequestParam long revision) throws Exception {
        return tx((q,u)->review(q,planId,u,revision,false));
    }

    @GetMapping("/trip-plans/{planId}/leases")
    public Map<String,Object> leases(@PathVariable UUID planId) throws Exception {
        return tx((q,u)->{
            q.plan(planId,u,false);
            ObjectNode result=JSON.createObjectNode().put("serverTime",java.time.Instant.now().toString());
            result.set("items",q.rows("""
                SELECT json_build_object('holderId',holder_id,'stopId',stop_id,'expiresAt',expires_at)
                FROM trip_leases l JOIN trip_stops s ON s.id=l.stop_id WHERE s.plan_id=? AND expires_at>now()
                """,planId));
            return result;
        });
    }

    @RequestMapping(value="/trip-plans/{planId}/stops/{stopId}/lease",method={RequestMethod.POST,RequestMethod.PUT})
    public Map<String,Object> acquire(@PathVariable UUID planId,@PathVariable UUID stopId,@RequestBody String body) throws Exception {
        var committed=tx((q,u)->{
            q.plan(planId,u,true);
            var b=parseBody(body);
            var result=q.first("""
                INSERT INTO trip_leases AS l(stop_id,holder_id,session_id,lease_id,expires_at)
                SELECT s.id,?,ms.id,?,clock_timestamp()+interval '30 seconds'
                FROM trip_stops s JOIN trip_plans p ON p.id=s.plan_id JOIN map_room_sessions ms ON ms.room_id=p.room_id
                WHERE s.plan_id=? AND s.id=? AND ms.id=? AND ms.member_id=? AND ms.disconnected_at IS NULL
                  AND (? OR EXISTS(SELECT FROM trip_leases WHERE stop_id=s.id AND expires_at>clock_timestamp()))
                ON CONFLICT(stop_id) DO UPDATE SET holder_id=excluded.holder_id,session_id=excluded.session_id,
                  lease_id=excluded.lease_id,expires_at=excluded.expires_at
                WHERE (l.expires_at<=clock_timestamp() AND ?) OR
                  (l.lease_id=excluded.lease_id AND l.session_id=excluded.session_id AND l.holder_id=excluded.holder_id)
                RETURNING json_build_object('stopId',stop_id,'holderId',holder_id,'expiresAt',expires_at)
                """,u,id(b,"leaseId"),planId,stopId,id(b,"sessionId"),u,request.getMethod().equals("POST"),request.getMethod().equals("POST"));
            check(!result.isMissingNode(),409,"LEASE_CONFLICT");
            return result;
        });
        realtime.notifyLease(planId,stopId);
        return committed;
    }

    @DeleteMapping("/trip-plans/{planId}/stops/{stopId}/lease")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@PathVariable UUID planId,@PathVariable UUID stopId,@RequestHeader("X-Plan-Session") UUID session,
            @RequestHeader("X-Plan-Lease") UUID lease) throws Exception {
        tx((q,u)->{
            q.plan(planId,u,true);
            q.update("""
                DELETE FROM trip_leases WHERE stop_id=? AND holder_id=? AND session_id=? AND lease_id=?
                AND EXISTS(SELECT FROM trip_stops WHERE id=? AND plan_id=?)
                """,stopId,u,session,lease,stopId,planId);
            return JSON.createObjectNode();
        });
        realtime.notifyLease(planId,stopId);
    }
    @PostMapping("/planner/places/catalog/search")
    public Object catalog(@RequestBody String input) throws Exception {
        return tx((q,u)->PlannerSearch.catalog(q,parseBody(input))).get("data");
    }

    @GetMapping("/planner/places/coverage")
    public Object coverage(@RequestParam String regionCode) throws Exception {
        return tx((q,u)->{
            var result=JSON.createObjectNode().put("regionCode",regionCode);
            result.set("items",q.rows("""
                SELECT json_build_object('category',category,'provider',provider,'dataAsOf',data_as_of)
                FROM planner_catalog WHERE active AND region_code=? GROUP BY category,provider,data_as_of ORDER BY category
                """,regionCode));
            return result;
        }).get("data");
    }

    @GetMapping("/planner/places/overview")
    public Object grid(@RequestParam int level,@RequestParam(defaultValue="ALL") String category) throws Exception {
        check((level==3||level==4)&&PlannerSearch.CATEGORIES.contains(category),400,"INVALID_QUERY");
        return tx((q,u)->{
            var result=JSON.createObjectNode().put("level",level);
            result.set("cells",q.rows("""
                SELECT json_build_object('id',cell_id,'lat',lat,'lng',lng,'count',sum(total))
                FROM planner_grid WHERE level=? AND (?='ALL' OR category=?) GROUP BY cell_id,lat,lng ORDER BY cell_id
                """,level,category,category));
            return result;
        }).get("data");
    }

    @PutMapping("/trip-plans/{planId}/stops/{stopId}/memo")
    public Map<String,Object> memo(@PathVariable UUID planId,@PathVariable UUID stopId,@RequestBody String input) throws Exception {
        return tx((q,u)->{
            var body=parseBody(input);
            var w=new PlanWriter(q,u,body,"memo/"+stopId);
            w.plan=planId;
            var meta=q.plan(planId,u,true);
            var prior=w.replay();
            if(!prior.isMissingNode()) return prior;
            var d=q.first("""
                SELECT to_json(s.day_id) FROM trip_stops s JOIN trip_leases l ON l.stop_id=s.id
                JOIN map_room_sessions ms ON ms.id=l.session_id
                WHERE s.plan_id=? AND s.id=? AND l.holder_id=? AND l.session_id=? AND l.lease_id=?
                AND l.expires_at>clock_timestamp() AND ms.disconnected_at IS NULL
                """,planId,stopId,u,id(body,"sessionId"),id(body,"leaseId"));
            check(!d.isMissingNode(),409,"LEASE_CONFLICT");
            long expected=body.path("expectedMemoVersion").asLong(-1);
            check(body.has("text") && (body.get("text").isTextual()||body.get("text").isNull()),400,"INVALID_TEXT");
            String text=body.path("text").asText(null);
            int affected=expected==0?q.update("INSERT INTO trip_memos VALUES(?,?,1) ON CONFLICT DO NOTHING",stopId,text):
                q.update("UPDATE trip_memos SET body=?,memo_version=memo_version+1 WHERE stop_id=? AND memo_version=?",text,stopId,expected);
            check(affected==1,409,"MEMO_CONFLICT");
            w.changed.add(UUID.fromString(d.asText()));
            q.update("UPDATE trip_plans SET revision=revision+1,updated_at=now() WHERE id=?",planId);
            var result=JSON.createObjectNode().put("opId",w.op.toString()).put("planId",planId.toString())
                .put("planRevision",meta.get("planRevision").asLong()+1);
            result.putArray("changedDayIds").add(d);
            result.putArray("createdStops");
            return w.save(result,"memo");
        });
    }

    @PostMapping("/map-rooms/{roomId}/trip-plan-exports")
    public Map<String,Object> export(@PathVariable UUID roomId,@RequestBody String input) throws Exception {
        return tx((q,u)->{
            var body=parseBody(input);
            var command=new PlanWriter(q,u,body,"export/"+roomId);
            UUID plan=id(body,"planId");
            var meta=q.plan(plan,u,true);
            check(id(meta,"roomId").equals(roomId),404,"PLAN_NOT_FOUND");
            var prior=q.first("""
                SELECT CASE WHEN r.request_fingerprint=? THEN json_build_object('exportId',r.export_id,
                'version',r.version,'sourceRevision',v.source_revision) ELSE 'false'::json END
                FROM trip_export_receipts r JOIN trip_export_versions v USING(export_id,version)
                WHERE r.owner_id=? AND r.op_id=?
                """,command.fingerprint,u,command.op);
            check(!prior.isBoolean(),409,"OP_MISMATCH");
            if(!prior.isMissingNode())return prior;
            long rev=body.path("expectedRevision").asLong(-1);
            var snapshot=review(q,plan,u,rev,false);
            var current=q.first("""
                SELECT json_build_object('id',e.id,'v',e.current_version,'rev',v.source_revision) FROM trip_exports e
                JOIN trip_export_versions v ON v.export_id=e.id AND v.version=e.current_version
                WHERE e.owner_id=? AND e.source_plan_id=? FOR UPDATE OF e
                """,u,plan);
            UUID key;
            long version;
            if(current.isMissingNode()){
                check(body.path("replaceExportId").isNull() && body.path("expectedExportVersion").isNull(),409,"EXPORT_CONFLICT");
                key=UUID.randomUUID();version=1;
                q.update("INSERT INTO trip_exports(id,owner_id,source_plan_id,current_version) VALUES(?,?,?,1)",key,u,plan);
            }else{
                key=id(current,"id");version=current.get("v").asLong();
                if(current.get("rev").asLong()!=rev){
                    check(key.toString().equals(body.path("replaceExportId").asText()) &&
                        body.path("expectedExportVersion").asLong()==version,409,"EXPORT_CONFLICT");
                    version++;
                    q.update("UPDATE trip_exports SET current_version=?,updated_at=now() WHERE id=?",version,key);
                }
            }
            q.update("""
                INSERT INTO trip_export_versions(export_id,version,source_revision,schema_version,snapshot)
                VALUES(?,?,?,1,?::jsonb) ON CONFLICT(export_id,version) DO NOTHING
                """,key,version,rev,snapshot.toString());
            q.update("INSERT INTO trip_export_receipts VALUES(?,?,?,?,?)",u,command.op,command.fingerprint,key,version);
            return JSON.createObjectNode().put("exportId",key.toString()).put("version",version).put("sourceRevision",rev);
        });
    }

    @GetMapping("/me/trip-plan-exports/{exportId}")
    public Map<String,Object> saved(@PathVariable UUID exportId,@RequestParam(required=false) Long version) throws Exception {
        return tx((q,u)->{
            var row=q.first("""
                SELECT json_build_object('exportId',e.id,'version',v.version,'sourceRevision',source_revision,
                  'snapshot',snapshot,'savedAt',v.created_at)
                FROM trip_exports e JOIN trip_export_versions v ON v.export_id=e.id AND v.version=coalesce(?,current_version)
                WHERE e.id=? AND e.owner_id=?
                """,version,exportId,u);
            check(!row.isMissingNode(),404,"EXPORT_NOT_FOUND");
            return row;
        });
    }

    @GetMapping({"/me/trip-plans","/me/trip-plan-exports"})
    public Map<String,Object> mine(@RequestParam(required=false) UUID cursor,@RequestParam(defaultValue="20") int limit) throws Exception {
        boolean exports=request.getRequestURI().endsWith("exports");
        check(limit>=1 && limit<=50,400,"INVALID_PAGE");
        return tx((q,u)->{
            var items=q.rows(exports?"""
                SELECT json_build_object('exportId',e.id,'version',v.version,'sourceRevision',source_revision,
                'title',snapshot#>>'{meta,title}','startDate',snapshot#>>'{meta,startDate}','endDate',snapshot#>>'{meta,endDate}',
                'savedAt',v.created_at,'coverUrl',null,'diary',(SELECT json_build_object('jobId',j.id,'state',j.state)
                  FROM diary_jobs j WHERE j.export_id=e.id AND j.version=v.version ORDER BY j.created_at DESC LIMIT 1))
                FROM trip_exports e JOIN trip_export_versions v ON v.export_id=e.id AND v.version=e.current_version
                WHERE owner_id=? AND (?::uuid IS NULL OR e.id>?) ORDER BY e.id LIMIT ?
                """:"""
                SELECT json_build_object('planId',p.id,'roomId',r.id,'title',title,'startDate',start_date,
                 'endDate',end_date,'planRevision',revision,'updatedAt',updated_at,'role',role)
                FROM trip_plans p JOIN map_rooms r ON r.id=p.room_id JOIN map_room_members m ON m.room_id=r.id
                WHERE m.member_id=? AND r.status='ACTIVE' AND (?::uuid IS NULL OR p.id>?) ORDER BY p.id LIMIT ?
                """,u,cursor,cursor,limit+1);
            ObjectNode page=JSON.createObjectNode().putNull("nextCursor");
            if(items.size()>limit){
                items.remove(limit);
                page.set("nextCursor",items.get(limit-1).path(exports?"exportId":"planId"));
            }
            if(exports)page.set("diaryRemaining",q.first("""
                SELECT to_json(coalesce((SELECT 3-reserved-used FROM diary_months WHERE owner_id=?
                AND month_kst=date_trunc('month',now() AT TIME ZONE 'Asia/Seoul')::date),3))
                """,u));
            page.set("items",items);
            return page;
        });
    }

    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.yrootlab.onmaru.web.mapcollab.ws.MapCollabSessionRegistry registry;

    @DeleteMapping({"/map-rooms/{roomId}","/map-rooms/{roomId}/members/me","/map-rooms/{roomId}/members/{memberId}"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID roomId,@PathVariable(required=false) UUID memberId) throws Exception {
        boolean close=request.getRequestURI().endsWith(roomId.toString()) && memberId==null;
        var deleted=tx((q,u)->{
            var role=q.first("""
                SELECT to_json(m.role) FROM map_rooms r JOIN map_room_members m ON r.id=m.room_id
                WHERE r.id=? AND m.member_id=? AND room_kind='PLANNER' AND status='ACTIVE' FOR UPDATE OF r,m
                """,roomId,u);
            boolean owner=role.asText().equals("OWNER");
            check(!role.isMissingNode() && (close||memberId!=null?owner:!owner),403,"ROLE_REQUIRED");
            if(close) q.update("UPDATE map_rooms SET status='CLOSED',closed_at=now(),closed_by=? WHERE id=?",u,roomId);
            else {
                UUID target=memberId==null?u:memberId;
                check(q.update("DELETE FROM map_room_members WHERE room_id=? AND member_id=? AND role='MEMBER'",roomId,target)==1,409,"MEMBER_CONFLICT");
                q.update("DELETE FROM trip_leases WHERE holder_id=? AND stop_id IN (SELECT s.id FROM trip_stops s JOIN trip_plans p ON p.id=s.plan_id WHERE room_id=?)",target,roomId);
                return JSON.createObjectNode().put("member",target.toString());
            }
            return JSON.createObjectNode();
        });
        if(registry!=null){
            if(close) registry.closeRoomSessions(roomId,4010,"ROOM_CLOSED");
            else registry.evict(roomId,UUID.fromString(((Map<?,?>)deleted.get("data")).get("member").toString()));
        }
    }

    @PutMapping("/map-rooms/{roomId}/owner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transfer(@PathVariable UUID roomId,@RequestBody String input) throws Exception {
        tx((q,u)->{
            UUID next=id(parseBody(input),"memberId");
            check(!next.equals(u)&&!q.first("SELECT to_json(id) FROM map_rooms WHERE id=? AND status='ACTIVE' AND room_kind='PLANNER' FOR UPDATE",roomId).isMissingNode(),409,"INVALID_OWNER");
            check(q.update("UPDATE map_room_members SET role='MEMBER' WHERE room_id=? AND role='OWNER' AND member_id=?",roomId,u)==1,403,"NOT_OWNER");
            check(q.update("UPDATE map_room_members SET role='OWNER' WHERE room_id=? AND member_id=?",roomId,next)==1,404,"MEMBER_NOT_FOUND");
            return JSON.createObjectNode();
        });
    }
    @org.springframework.beans.factory.annotation.Value("${onmaru.planner.kakao-key:}")
    private String kakaoKey;

    @PostMapping("/planner/places/kakao/search")
    public Object local(@RequestBody String input) throws Exception {
        return JSON.convertValue(external.local(authenticate(),parseBody(input),kakaoKey),Object.class);
    }

    @PostMapping("/trip-plans/{planId}/suggestions")
    public Object suggest(@PathVariable UUID planId,@RequestBody String input) throws Exception {
        return tx((q,u)->{
            q.plan(planId,u,false);
            var body=parseBody(input);
            UUID day=id(body,"dayId");
            check(!q.first("SELECT to_json(true) FROM trip_days WHERE id=? AND plan_id=?",day,planId).isMissingNode(),404,"DAY_NOT_FOUND");
            var used=new HashSet<String>();
            for(var item:q.rows("SELECT to_json(place_public_id) FROM trip_stops WHERE day_id=? AND place_public_id IS NOT NULL",day))
                used.add(item.asText());
            var result=JSON.createObjectNode().put("dayId",day.toString());
            var list=result.putArray("items");
            for(var item:PlannerSearch.catalog(q,body.path("search")).path("items")){
                if(used.add(item.path("placeId").asText())) list.add(item);
                if(list.size()==5) break;
            }
            return result;
        });
    }

    @org.springframework.beans.factory.annotation.Autowired
    private PlannerAi ai;

    static JsonNode diary(PlanDb q,UUID owner,UUID job) throws SQLException {
        var row=q.first("""
            SELECT json_build_object('jobId',id,'exportId',export_id,'version',version,'state',state,
              'remaining',3-used-reserved,'result',result)
            FROM diary_jobs JOIN diary_months USING(owner_id,month_kst) WHERE owner_id=? AND id=?
            """,owner,job);
        check(!row.isMissingNode(),404,"DIARY_NOT_FOUND");
        return row;
    }

    @GetMapping("/me/diary-jobs/{jobId}/art/{page}")
    public ResponseEntity<byte[]> diaryImage(@PathVariable UUID jobId,@PathVariable int page) throws Exception {
        var owner=authenticate();
        check(page>=1&&page<=4,404,"ART_NOT_FOUND");
        var data=source.getIfAvailable();
        check(data!=null,503,"PLANNER_UNAVAILABLE");
        try(var c=data.getConnection();var ps=c.prepareStatement("""
            SELECT a.mime,a.content FROM onmaru.diary_art a JOIN onmaru.diary_jobs j ON j.id=a.job_id
            WHERE j.owner_id=? AND j.id=? AND j.state='SUCCEEDED' AND a.page=?
            """)){
            ps.setObject(1,owner);ps.setObject(2,jobId);ps.setInt(3,page);
            try(var rs=ps.executeQuery()){
                check(rs.next(),404,"ART_NOT_FOUND");
                return ResponseEntity.ok().header("Cache-Control","private, no-store")
                    .header("X-Content-Type-Options","nosniff")
                    .contentType(MediaType.parseMediaType(rs.getString(1))).body(rs.getBytes(2));
            }
        }
    }

    @GetMapping("/me/diary-jobs/{jobId}")
    public Object getDiary(@PathVariable UUID jobId) throws Exception {
        return tx((q,u)->diary(q,u,jobId));
    }

    @PostMapping("/me/trip-plan-exports/{exportId}/diaries")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object generate(@PathVariable UUID exportId,@RequestBody String input) throws Exception {
        return tx((q,u)->{
            var b=parseBody(input);
            var cmd=new PlanWriter(q,u,b,"diary/"+exportId);
            long version=b.path("version").asLong();
            check(version>0&&b.size()==2&&b.path("version").isIntegralNumber(),400,"INVALID_VERSION");
            check(!q.first("""
                SELECT to_json(true) FROM trip_exports e JOIN trip_export_versions v ON v.export_id=e.id
                WHERE e.id=? AND e.owner_id=? AND v.version=? FOR UPDATE OF e
                """,exportId,u,version).isMissingNode(),404,"EXPORT_NOT_FOUND");
            var old=q.first("SELECT json_build_object('id',id,'same',request_fingerprint=?) FROM diary_jobs WHERE owner_id=? AND op_id=?",cmd.fingerprint,u,cmd.op);
            if(!old.isMissingNode()){
                check(old.path("same").asBoolean(),409,"OP_MISMATCH");
                return diary(q,u,id(old,"id"));
            }
            check(ai.enabled,503,"DIARY_UNAVAILABLE");
            var month=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).withDayOfMonth(1);
            q.update("INSERT INTO diary_months(owner_id,month_kst) VALUES(?,?) ON CONFLICT DO NOTHING",u,month);
            check(q.update("UPDATE diary_months SET reserved=reserved+1 WHERE owner_id=? AND month_kst=? AND reserved+used<3",u,month)==1,429,"DIARY_LIMIT");
            var key=UUID.randomUUID();
            q.update("""
                INSERT INTO diary_jobs(id,owner_id,month_kst,op_id,request_fingerprint,export_id,version,state,expires_at)
                VALUES(?,?,?,?,?,?,?,'QUEUED',now()+interval '15 minutes')
                """,key,u,month,cmd.op,cmd.fingerprint,exportId,version);
            return diary(q,u,key);
        });
    }
}
