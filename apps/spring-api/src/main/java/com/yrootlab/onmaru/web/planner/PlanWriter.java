package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.sql.*;
import java.time.LocalDate;
import java.security.MessageDigest;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

final class PlanWriter {
    final PlanDb q;
    final UUID user, op;
    final JsonNode body;
    final byte[] fingerprint;
    UUID plan;
    final Set<UUID> changed=new LinkedHashSet<>();
    final ArrayNode created=JSON.createArrayNode();
    final Map<UUID,UUID> addedByClient = new HashMap<>();
    boolean meta;

    PlanWriter(PlanDb q,UUID user,JsonNode body,String route) throws Exception {
        this.q=q;this.user=user;this.body=body;
        op=id(body,"opId");
        fingerprint=MessageDigest.getInstance("SHA-256").digest((route+"\n"+body).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    JsonNode replay() throws SQLException {
        var prior=q.first("""
            SELECT CASE WHEN actor_id=? AND request_fingerprint=? THEN receipt ELSE 'false'::jsonb END
            FROM trip_events WHERE plan_id=? AND op_id=?
            """,user,fingerprint,plan,op);
        check(!prior.isBoolean(),409,"OP_MISMATCH");
        return prior;
    }

    JsonNode save(ObjectNode result,String kind) throws SQLException {
        q.update("""
            INSERT INTO trip_events(plan_id,revision,op_id,actor_id,kind,request_fingerprint,receipt,changed_day_ids,meta_changed)
            SELECT id,revision,?,?,?,?,?::jsonb,?::uuid[],? FROM trip_plans WHERE id=?
            """,op,user,kind,fingerprint,result.toString(),q.db.createArrayOf("uuid",changed.toArray()),meta,plan);
        return result;
    }

    static String title(JsonNode node){
        String s=node.path("title").asText("").strip();
        check(!s.isBlank() && s.codePointCount(0,s.length())<=30,422,"INVALID_TITLE");
        return s;
    }

    JsonNode create(UUID room) throws SQLException {
        var owner=q.first("""
            SELECT to_json(r.id) FROM map_rooms r JOIN map_room_members m ON r.id=m.room_id
            WHERE r.id=? AND m.member_id=? AND m.role='OWNER' AND r.status='ACTIVE'
            AND (expires_at IS NULL OR expires_at>now()) FOR UPDATE OF r,m
            """,room,user);
        check(!owner.isMissingNode(),403,"NOT_OWNER");
        var existing=q.first("SELECT to_json(id) FROM trip_plans WHERE room_id=?",room);
        if(!existing.isMissingNode()){
            plan=UUID.fromString(existing.asText());
            var result=replay();
            check(!result.isMissingNode(),409,"PLAN_EXISTS");
            return result;
        }
        check("Asia/Seoul".equals(body.path("timeZone").asText()),422,"INVALID_ZONE");
        plan=UUID.randomUUID();
        var start=LocalDate.parse(body.path("startDate").asText());
        var end=LocalDate.parse(body.path("endDate").asText());
        check(q.update("""
            UPDATE map_rooms SET room_kind='PLANNER',expires_at=NULL WHERE id=?
            AND NOT EXISTS(SELECT FROM map_room_members WHERE room_id=? AND member_id<>?)
            AND NOT EXISTS(SELECT FROM map_room_pins WHERE room_id=? AND removed_at IS NULL)
            AND NOT EXISTS(SELECT FROM map_room_sessions WHERE room_id=? AND disconnected_at IS NULL)
            """,room,room,user,room,room)==1,409,"ROOM_NOT_PRIVATE");
        q.update("INSERT INTO trip_plans(id,room_id,title,start_date,end_date) VALUES(?,?,?,?,?)",plan,room,title(body),start,end);
        q.update("INSERT INTO trip_days(id,plan_id,service_date) SELECT gen_random_uuid(),?,?::date+i FROM generate_series(0,?::date-?::date) i",plan,start,end,start);
        meta=true;
        return save(JSON.createObjectNode().put("planId",plan.toString()).put("roomId",room.toString()).put("planRevision",1),"create");
    }

    UUID day(JsonNode action,String field) throws SQLException {
        UUID d=id(action,field);
        if(changed.add(d)) check(q.update("""
            UPDATE trip_days SET day_version=day_version+1 WHERE plan_id=? AND id=? AND day_version=?
            """,plan,d,body.path("expectedDayVersions").path(d.toString()).asLong(-1))==1,409,"DAY_CONFLICT");
        return d;
    }

    List<UUID> order(UUID day) throws SQLException {
        var list=new ArrayList<UUID>();
        q.rows("SELECT to_json(id) FROM trip_stops WHERE day_id=? ORDER BY position",day)
            .forEach(x->list.add(UUID.fromString(x.asText())));
        return list;
    }

    void link(UUID day,UUID a,UUID b,JsonNode leg) throws SQLException {
        if(a==null || b==null){
            check(leg.isNull()||leg.isMissingNode(),422,"INVALID_LEG");return;
        }
        check(leg.isObject(),422,"MISSING_LEG");
        q.update("INSERT INTO trip_legs VALUES (?,?,?,?,?)",day,a,b,leg.path("mode").asText(),number(leg,"travelMin"));
    }

    void detach(UUID d,UUID stop,JsonNode action) throws SQLException {
        var list=order(d);
        int pos=list.indexOf(stop);
        check(pos>=0,409,"STOP_CONFLICT");
        q.update("DELETE FROM trip_legs WHERE day_id=? AND (from_stop_id=? OR to_stop_id=?)",d,stop,stop);
        q.update("UPDATE trip_stops SET position=position-1 WHERE day_id=? AND position>?",d,pos+1);
        link(d,pos==0?null:list.get(pos-1),pos+1==list.size()?null:list.get(pos+1),action.path("bridgeLeg"));
    }

    void insert(UUID d,UUID stop,JsonNode action,boolean add) throws SQLException {
        var list=order(d);
        list.remove(stop);
        var anchor=action.path("anchor");
        var after=anchor.path("afterStopId");
        UUID previous=after.isNull()?null:id(anchor,"afterStopId");
        if(anchor.hasNonNull("afterClientId")){
            check(add && after.isNull(),422,"INVALID_ANCHOR");
            previous=addedByClient.get(id(anchor,"afterClientId"));
            check(previous!=null,422,"INVALID_ANCHOR");
        }
        int pos=previous==null?0:list.indexOf(previous)+1;
        check(previous==null||pos>0,422,"INVALID_ANCHOR");
        UUID a=pos==0?null:list.get(pos-1), b=pos==list.size()?null:list.get(pos);
        check(Objects.equals(anchor.path("beforeStopId").asText(null),b==null?null:b.toString()),422,"INVALID_ANCHOR");
        q.update("DELETE FROM trip_legs WHERE day_id=? AND from_stop_id=? AND to_stop_id=?",d,a,b);
        q.update("UPDATE trip_stops SET position=position+1 WHERE day_id=? AND id<>? AND position>?",d,stop,pos);
        if(add){
            var place=action.path("place");
            if(place.has("custom") && place.size()==1){
                var c=place.get("custom");
                var point=c.path("point");
                UUID custom=UUID.randomUUID();
                check(point.isNull() || (point.path("lat").isNumber() && point.path("lng").isNumber()),422,"INVALID_POINT");
                q.update("INSERT INTO trip_custom_places VALUES(?,?,?,?,?,?)",custom,plan,c.path("name").asText(""),
                    c.path("kind").asText(),point.isNull()?null:point.get("lat").doubleValue(),point.isNull()?null:point.get("lng").doubleValue());
                q.update("INSERT INTO trip_stops(id,plan_id,day_id,position,custom_place_id,stay_min,fixed_start_min,cost_krw) VALUES(?,?,?,?,?,?,?,?)",
                    stop,plan,d,pos+1,custom,number(action,"stayMin"),number(action,"fixedStartMin"),number(action,"costKrw"));
            }else{
                check(place.path("placeId").asText().matches("p-(?!ext-)[a-z0-9-]+") && !place.has("custom"),422,"INVALID_PLACE");
                check(q.update("""
                    INSERT INTO trip_stops(id,plan_id,day_id,position,place_public_id,catalog_name,catalog_lat,catalog_lng,
                      catalog_category,catalog_revision_id,catalog_provider,catalog_data_as_of,stay_min,fixed_start_min,cost_krw)
                    SELECT ?,?,?,?,public_id,name,lat,lng,category,revision_id,provider,data_as_of,?,?,?
                    FROM planner_catalog WHERE active AND public_id=? AND
                    (revision_id=? OR (provider='ONMARU' AND ?))
                    FOR SHARE
                    """,stop,plan,d,pos+1,number(action,"stayMin"),number(action,"fixedStartMin"),number(action,"costKrw"),
                    place.get("placeId").asText(),place.has("catalogRevisionId")?id(place,"catalogRevisionId"):null,
                    !place.has("catalogRevisionId"))==1,409,"PLACE_CHANGED");
            }
            if(action.path("memo").isTextual()) q.update("INSERT INTO trip_memos VALUES(?,?,1)",stop,action.get("memo").asText());
            UUID client=id(action,"clientId");
            check(addedByClient.putIfAbsent(client,stop)==null,422,"DUPLICATE_CLIENT_ID");
            created.addObject().put("clientId",client.toString()).put("stopId",stop.toString());
        }else q.update("UPDATE trip_stops SET day_id=?,position=?,fixed_start_min=? WHERE id=?",d,pos+1,number(action,"fixedStartMin"),stop);
        link(d,a,stop,action.path("incomingLeg"));
        link(d,stop,b,action.path("outgoingLeg"));
    }

    void apply(JsonNode action) throws SQLException {
        String type=action.path("type").asText();
        switch(type){
            case "rename" -> {
                meta=true;
                q.update("UPDATE trip_plans SET title=? WHERE id=?",title(action),plan);
            }
            case "setPalette" -> {
                meta=true;
                var palette=new LinkedHashSet<String>();
                action.path("palette").forEach(n->palette.add(n.asText()));
                check(palette.size()==7 && action.path("palette").size()==7,422,"INVALID_PALETTE");
                q.update("UPDATE trip_plans SET palette=? WHERE id=?",q.db.createArrayOf("text",palette.toArray()),plan);
            }
            case "resizeRange","shiftRange" -> {
                meta=true;
                var first=LocalDate.parse(action.path("startDate").asText());
                q.update("SET CONSTRAINTS trip_service_date_uk DEFERRED");
                if(type.equals("shiftRange")){
                    q.update("UPDATE trip_days SET service_date=?::date+(service_date-p.start_date),day_version=day_version+1 FROM trip_plans p WHERE plan_id=p.id AND p.id=?",first,plan);
                    q.update("UPDATE trip_plans SET start_date=?,end_date=?::date+(end_date-start_date) WHERE id=?",first,first,plan);
                }else{
                    var last=LocalDate.parse(action.path("endDate").asText());
                    var removed=q.rows("SELECT to_json(id) FROM trip_days WHERE plan_id=? AND service_date NOT BETWEEN ? AND ?",plan,first,last);
                    var confirmed=action.path("confirmedRemovedDayIds");
                    check(confirmed.isArray() && confirmed.size()==removed.size(),409,"CONFIRM_REMOVAL");
                    for(var d:removed){
                        check(java.util.stream.StreamSupport.stream(confirmed.spliterator(),false).anyMatch(d::equals),409,"CONFIRM_REMOVAL");
                        changed.add(UUID.fromString(d.asText()));
                    }
                    q.update("UPDATE trip_plans SET start_date=?,end_date=? WHERE id=?",first,last,plan);
                    q.update("DELETE FROM trip_days WHERE plan_id=? AND service_date NOT BETWEEN ? AND ?",plan,first,last);
                    q.update("""
                        INSERT INTO trip_days(id,plan_id,service_date)
                        SELECT gen_random_uuid(),?,?::date+i FROM generate_series(0,?::date-?::date) i
                        WHERE NOT EXISTS(SELECT FROM trip_days WHERE plan_id=? AND service_date=?::date+i)
                        """,plan,first,last,first,plan,first);
                }
                q.rows("SELECT to_json(id) FROM trip_days WHERE plan_id=?",plan).forEach(n->changed.add(UUID.fromString(n.asText())));
            }
            case "addVisit" -> insert(day(action,"toDayId"),UUID.randomUUID(),action,true);
            case "moveVisit","removeVisit","updateVisit" -> {
                UUID stop=id(action,"stopId"),from=day(action,type.equals("updateVisit")?"dayId":"fromDayId");
                check(q.update("UPDATE trip_stops SET stop_version=stop_version+1 WHERE day_id=? AND id=? AND stop_version=?",
                    from,stop,action.path("expectedStopVersion").asLong(-1))==1,409,"STOP_CONFLICT");
                if(type.equals("updateVisit")){
                    if(action.hasNonNull("custom")){
                        var c=action.get("custom");
                        var point=c.path("point");
                        check(point.isNull()||(point.path("lat").isNumber()&&point.path("lng").isNumber()),422,"INVALID_POINT");
                        check(q.update("""
                            UPDATE trip_custom_places SET name=?,kind=?,lat=?,lng=?
                            WHERE plan_id=? AND id=(SELECT custom_place_id FROM trip_stops WHERE id=?)
                            """,c.path("name").asText(""),c.path("kind").asText(""),
                            point.isNull()?null:point.get("lat").doubleValue(),
                            point.isNull()?null:point.get("lng").doubleValue(),plan,stop)==1,422,"NOT_CUSTOM");
                    }
                    q.update("UPDATE trip_stops SET stay_min=?,fixed_start_min=?,cost_krw=? WHERE id=?",
                        number(action,"stayMin"),number(action,"fixedStartMin"),number(action,"costKrw"),stop);
                }else{
                    detach(from,stop,action);
                    if(type.equals("removeVisit")) q.update("DELETE FROM trip_stops WHERE id=?",stop);
                    else insert(day(action,"toDayId"),stop,action,false);
                }
            }
            case "updateLeg" -> {
                var leg=action.path("leg");
                check(q.update("UPDATE trip_legs SET mode=?,travel_min=? WHERE day_id=? AND from_stop_id=? AND to_stop_id=?",
                    leg.path("mode").asText(),number(leg,"travelMin"),day(action,"dayId"),id(leg,"fromStopId"),id(leg,"toStopId"))==1,409,"INVALID_LEG");
            }
            default -> throw new Failure(422,"INVALID_OPERATION");
        }
    }

    JsonNode edit(UUID key,boolean preview) throws SQLException {
        plan=key;
        var cached=q.first("""
            SELECT e.receipt FROM trip_events e JOIN trip_plans p ON p.id=e.plan_id
            JOIN map_rooms r ON r.id=p.room_id JOIN map_room_members m ON m.room_id=r.id
            WHERE e.plan_id=? AND e.op_id=? AND e.actor_id=? AND e.request_fingerprint=?
              AND r.status='ACTIVE' AND m.member_id=?
            """,plan,op,user,fingerprint,user);
        if(!cached.isMissingNode()){
            return cached;
        }
        var current=q.plan(plan,user,true);
        var prior=replay();
        if(!prior.isMissingNode()) return prior;
        long rev=current.get("planRevision").longValue();
        var ops=body.path("operations");
        check(ops.isArray() && !ops.isEmpty() && ops.size()<=300,400,"INVALID_COMMAND");
        check(rev==body.path("baseRevision").asLong(-1) &&
            current.get("metaVersion").longValue()==body.path("expectedMetaVersion").asLong(-1),409,"VERSION_CONFLICT");
        var leases=q.rows("""
            SELECT json_build_object('stopId',l.stop_id,'sessionId',l.session_id,'leaseId',l.lease_id,'owner',l.holder_id)
            FROM trip_leases l JOIN trip_stops s ON s.id=l.stop_id WHERE s.plan_id=? AND l.expires_at>now()
            """,plan);
        for(var lease:leases){
            for(var action:ops) if(lease.get("stopId").equals(action.get("stopId")) ||
                action.path("type").asText().endsWith("Range")){
                boolean ok=false;
                for(var proof:body.path("leaseProofs")) ok|=user.equals(id(lease,"owner")) && proof.equals(((ObjectNode)lease.deepCopy()).without("owner"));
                check(ok,409,"LEASE_CONFLICT");
            }
        }
        for(var action:ops) apply(action);
        q.update("UPDATE trip_plans SET revision=revision+1,meta_version=meta_version+?,updated_at=now() WHERE id=?",meta?1:0,plan);
        var full=q.read(q.plan(plan,user,false));
        int count=0;
        for(var d:full.get("days")) count+=d.get("stops").size();
        check(count<=300,422,"PLAN_LIMIT");
        var result=JSON.createObjectNode().put("opId",op.toString());
        if(preview){
            result.put("atRevision",rev);
            var days=result.putArray("days");
            for(var d:full.get("days")) if(changed.contains(id(d,"dayId"))||meta){
                var day=days.addObject().put("dayId",d.get("dayId").asText());
                day.set("totals",d.get("totals"));
                var visits=day.putArray("visits");
                for(var stop:d.get("stops")){
                    var visit=visits.addObject();
                    var visitId=stop.get("stopId");
                    for(var added:created) if(added.get("stopId").equals(visitId)) visitId=added.get("clientId");
                    visit.set("visitKey",visitId);
                    visit.set("arrivalMin",stop.get("arrivalMin"));
                    visit.set("departureMin",stop.get("departureMin"));
                }
            }
            return result;
        }
        result.put("planId",plan.toString()).put("planRevision",rev+1);
        result.set("changedDayIds",JSON.valueToTree(changed));
        result.set("createdStops",created);
        return save(result,"edit");
    }
}
