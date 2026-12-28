package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.sql.*;
import java.util.*;

final class PlanDb {
    static final ObjectMapper JSON = new ObjectMapper();
    final Connection db;

    PlanDb(Connection db) throws SQLException {
        this.db = db;
        update("SET LOCAL search_path=onmaru,pg_catalog");
        update("SET LOCAL lock_timeout='3s'");
    }

    static final class Failure extends RuntimeException {
        final int status;
        Failure(int status, String code) { super(code); this.status=status; }
    }

    static void check(boolean ok,int status,String code) {
        if (!ok) throw new Failure(status,code);
    }

    static UUID id(JsonNode obj,String key) {
        return UUID.fromString(obj.path(key).asText());
    }

    static Integer number(JsonNode obj,String key) {
        var n=obj.path(key);
        if (n.isNull()) return null;
        check(n.isIntegralNumber() && n.canConvertToInt(),400,"INVALID_NUMBER");
        return n.intValue();
    }

    PreparedStatement prepare(String sql,Object... args) throws SQLException {
        var st=db.prepareStatement(sql);
        for(int i=0;i<args.length;i++) st.setObject(i+1,args[i]);
        return st;
    }

    int update(String sql,Object... args) throws SQLException {
        try(var st=prepare(sql,args)){ return st.executeUpdate(); }
    }

    ArrayNode rows(String sql,Object... args) throws SQLException {
        var list=JSON.createArrayNode();
        try(var st=prepare(sql,args);var rs=st.executeQuery()){
            while(rs.next()) list.add(parse(rs.getString(1)));
        }
        return list;
    }

    static JsonNode parse(String raw) {
        try {return JSON.readTree(raw);}
        catch(Exception e){throw new IllegalStateException(e);}
    }

    JsonNode first(String sql,Object... args) throws SQLException {
        return rows(sql,args).path(0);
    }

    ObjectNode plan(UUID plan,UUID user,boolean lock) throws SQLException {
        var row=first("""
            SELECT json_build_object('planId',p.id,'roomId',p.room_id,'roomSeq',r.last_event_seq,
              'title',title,'timeZone',time_zone,'startDate',start_date,'endDate',end_date,'palette',palette,
              'metaVersion',meta_version,'planRevision',revision)
            FROM trip_plans p JOIN map_rooms r ON r.id=p.room_id
            JOIN map_room_members m ON m.room_id=p.room_id
            WHERE p.id=? AND m.member_id=? AND r.status='ACTIVE'
            """+(lock?" FOR UPDATE OF p,m":""),plan,user);
        check(!row.isMissingNode(),404,"PLAN_NOT_FOUND");
        return (ObjectNode)row;
    }

    ObjectNode read(ObjectNode meta) throws SQLException {
        UUID plan=id(meta,"planId");
        var page=JSON.createObjectNode();
        page.set("roomId",meta.remove("roomId"));
        page.set("roomSeq",meta.remove("roomSeq"));
        page.putNull("expiresAt");
        page.set("meta",meta);
        var days=rows("""
            SELECT json_build_object('dayId',id,'dayVersion',day_version,'date',service_date,
                'stops','[]'::json,'legs','[]'::json)
            FROM trip_days WHERE plan_id=? ORDER BY service_date
            """,plan);
        page.set("days",days);
        var index=new HashMap<String,JsonNode>();
        days.forEach(d->index.put(d.path("dayId").asText(),d));
        var stops=rows("""
            SELECT json_build_object('day',s.day_id,'stopId',s.id,'position',s.position,'stopVersion',s.stop_version,
              'placeId',s.place_public_id,'customPlaceId',s.custom_place_id,'name',coalesce(c.name,s.catalog_name),
              'catalogSnapshot',CASE WHEN s.catalog_revision_id IS NOT NULL THEN json_build_object(
                 'provider',s.catalog_provider,'category',s.catalog_category,'dataAsOf',s.catalog_data_as_of,
                 'catalogRevisionId',s.catalog_revision_id) END,
              'point',CASE WHEN coalesce(c.lat,s.catalog_lat) IS NOT NULL THEN
                json_build_object('lat',coalesce(c.lat,s.catalog_lat),'lng',coalesce(c.lng,s.catalog_lng)) END,
              'kind',coalesce(c.kind,s.catalog_category),'stayMin',stay_min,'fixedStartMin',fixed_start_min,
              'costKrw',cost_krw,'memo',m.body,'memoVersion',coalesce(m.memo_version,0),'thumbnailUrl',null)
            FROM trip_stops s LEFT JOIN trip_custom_places c ON c.id=s.custom_place_id
            LEFT JOIN trip_memos m ON m.stop_id=s.id WHERE s.plan_id=? ORDER BY s.position
            """,plan);
        for(var s:stops) ((ArrayNode)index.get(((ObjectNode)s).remove("day").asText()).get("stops")).add(s);
        var legs=rows("""
            SELECT json_build_object('day',l.day_id,'fromStopId',l.from_stop_id,'toStopId',l.to_stop_id,
              'mode',mode,'travelMin',travel_min)
            FROM trip_legs l JOIN trip_stops s ON s.id=l.from_stop_id WHERE s.plan_id=? ORDER BY s.position
            """,plan);
        for(var l:legs) ((ArrayNode)index.get(((ObjectNode)l).remove("day").asText()).get("legs")).add(l);
        var summary=page.putArray("summary");
        for(var d:days){
            calculate((ObjectNode)d);
            var brief=(ObjectNode)d.deepCopy();
            brief.remove(List.of("stops","legs"));
            summary.add(brief);
        }
        return page;
    }

    static void calculate(ObjectNode day) {
        var stops=day.get("stops");
        var legs=day.get("legs");
        check(legs.size()==Math.max(0,stops.size()-1),422,"INVALID_LEGS");
        Integer end=600;
        int stay=0, travel=0, unknown=0, wait=0, costs=0;
        long amount=0;
        for(int i=0;i<stops.size();i++){
            var s=(ObjectNode)stops.get(i);
            if(i>0){
                var leg=legs.get(i-1);
                check(leg.get("fromStopId").equals(stops.get(i-1).get("stopId")) &&
                    leg.get("toStopId").equals(s.get("stopId")),422,"INVALID_LEGS");
                Integer minutes=number(leg,"travelMin");
                if(minutes==null){unknown++;end=null;}
                else {travel+=minutes;if(end!=null) end+=minutes;}
            }
            Integer fixed=number(s,"fixedStartMin");
            if(fixed!=null && end!=null && i>0){
                check(fixed>=end,422,"INVALID_SCHEDULE");
                wait+=fixed-end;
            }
            if(fixed!=null) end=fixed;
            s.put("arrivalMin",end);
            int duration=s.path("stayMin").intValue();
            stay+=duration;
            if(end!=null) end+=duration;
            check(end==null || end<=1440,422,"INVALID_SCHEDULE");
            s.put("departureMin",end);
            if(!s.path("costKrw").isNull()){costs++;amount+=s.path("costKrw").longValue();}
        }
        day.putObject("totals").put("stopCount",stops.size()).put("stayMin",stay)
            .put("knownTravelMin",travel).put("unknownLegCount",unknown)
            .put("waitMin",unknown==0?Integer.valueOf(wait):null).put("costKrw",amount).put("costCount",costs);
    }
}
