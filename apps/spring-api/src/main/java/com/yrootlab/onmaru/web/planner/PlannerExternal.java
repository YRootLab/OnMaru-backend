package com.yrootlab.onmaru.web.planner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import static com.yrootlab.onmaru.web.planner.PlanDb.*;

@org.springframework.stereotype.Component
final class PlannerExternal {
    private final HttpClient client;

    PlannerExternal(){
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    }

    PlannerExternal(HttpClient client){ this.client=client; }
    private static final Map<UUID,Deque<Long>> calls=new HashMap<>();

    private static synchronized void reserve(UUID member){
        long now=System.nanoTime();
        calls.values().removeIf(times->now-times.getLast()>=1_000_000_000L);
        var times=calls.computeIfAbsent(member,k->new ArrayDeque<>());
        times.removeIf(t->now-t>=1_000_000_000L);
        check(times.size()<2,429,"RATE_LIMIT");
        times.add(now);
    }

    ObjectNode local(UUID member,JsonNode b,String key){
        String query=b.path("query").asText("").strip();
        int page=b.path("page").asInt();
        check(!query.isBlank()&&query.length()<=80&&page>0&&page<=3&&b.size()==2,400,"INVALID_QUERY");
        check(!key.isBlank(),503,"LOCAL_UNAVAILABLE");
        reserve(member);
        var endpoint=URI.create("https://dapi.kakao.com/v2/local/search/keyword.json?size=10&page="+page+
            "&query="+URLEncoder.encode(query,StandardCharsets.UTF_8));
        var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(3)).header("Authorization","KakaoAK "+key).GET().build();
        try{
            var response=client.send(request,HttpResponse.BodyHandlers.ofString());
            check(response.statusCode()!=429,429,"RATE_LIMIT");
            check(response.statusCode()==200,503,"LOCAL_UNAVAILABLE");
            return project(JSON.readTree(response.body()),page);
        }catch(HttpTimeoutException t){throw new Failure(504,"LOCAL_TIMEOUT");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new Failure(503,"LOCAL_UNAVAILABLE");}
        catch(java.io.IOException e){throw new Failure(503,"LOCAL_UNAVAILABLE");}
    }

    static ObjectNode project(JsonNode raw,int page){
        check(raw.at("/meta/is_end").isBoolean()&&raw.path("documents").isArray()&&raw.get("documents").size()<=10,503,"LOCAL_UNAVAILABLE");
        var result=JSON.createObjectNode().put("source","KAKAO_LIVE").put("hasMore",page<3&&!raw.at("/meta/is_end").asBoolean());
        var items=result.putArray("items");
        for(var row:raw.get("documents")){
            String name=row.path("place_name").asText("");
            String link=row.path("place_url").asText("").replaceFirst("^http://place[.]map[.]kakao[.]com/","https://place.map.kakao.com/");
            check(!name.isBlank()&&link.matches("https://place[.]map[.]kakao[.]com/[0-9]+"),503,"LOCAL_UNAVAILABLE");
            items.addObject().put("name",name).put("address",row.path("address_name").asText(""))
                .put("category",row.path("category_name").asText("")).put("placeUrl",link);
        }
        return result;
    }
}
