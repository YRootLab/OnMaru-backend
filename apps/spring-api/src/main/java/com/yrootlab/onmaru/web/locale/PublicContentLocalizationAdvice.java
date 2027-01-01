package com.yrootlab.onmaru.web.locale;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.*;
import org.springframework.http.server.*;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import java.util.*;
import java.util.regex.Pattern;

/** Presentation adapter for an explicit allowlist of public catalog APIs, never member/UGC APIs. */
@RestControllerAdvice
public final class PublicContentLocalizationAdvice implements ResponseBodyAdvice<Object> {
    private static final Set<String> FIELDS=Set.of("name","title","audioTitle","summary","description","overview",
            "regionName","address","addr","label","categoryLabel","conditionLabel","placeName","locationName","subtitle",
            "sigunguName","areaName","districtName","caption","highlight","category","categoryName","formattedDuration","playTime","shortDescription","alt","heading","body","intro","openingHours","admissionFee","directions","canonicalTitle","workTitle","displayTitle","roleLabel");
    private static final Set<String> TEXT_ARRAYS=Set.of("highlights","contentTags","tags","vibeTags","features","amenities","summaryPoints","placeSummaryPoints","workTags");
    private static final Set<String> EXCLUDED=Set.of("author","member","owner","user","comments","source","sources","evidence","sourceRefs");
    private static final Pattern KOREAN=Pattern.compile("[가-힣]");
    private final PublicContentLocalizer localizer;
    private final ObjectMapper mapper;
    public PublicContentLocalizationAdvice(PublicContentLocalizer localizer,ObjectMapper mapper) {
        this.localizer=localizer; this.mapper=mapper;
    }
    @Override public boolean supports(MethodParameter method,Class<? extends HttpMessageConverter<?>> converter) {
        return org.springframework.http.converter.json.MappingJackson2HttpMessageConverter.class.isAssignableFrom(converter)
                || org.springframework.http.converter.json.JacksonJsonHttpMessageConverter.class.isAssignableFrom(converter);
    }
    static boolean publicPath(String path) {
        return path.matches("/api/(v1/)?home/(curated-courses|course-categories|trending-sounds|popular-sounds|popular-regions|festivals)")
                || path.matches("/api/v1/places/[^/]+/k-contents")
                || path.matches("/api/(stories(/nearby)?|recommendation|map/places)")
                || "/api/v1/stamps".equals(path)
                || path.matches("/api/v1/(k-contents/works|hanoks|places|discovery/places|discovery/topics|discover/places|odii/stories|odii/regions|audio/regions|map/info|map/places)(/[^/]+)?");
    }
    static boolean journeyPath(String path) { return path.matches("/api/v1/explorations/[0-9a-f-]{36}(/turns)?"); }
    static boolean stampBookPath(String path) { return "/api/v1/me/stamp-book".equals(path); }
    static boolean savedPlaceRequest(ServerHttpRequest request) {
        return "/api/v1/saved-resources".equals(request.getURI().getPath())
            && request instanceof ServletServerHttpRequest servlet
            && "PLACE".equals(servlet.getServletRequest().getParameter("type"));
    }
    @Override public Object beforeBodyWrite(Object body,MethodParameter method,MediaType type,
            Class<? extends HttpMessageConverter<?>> converter,ServerHttpRequest request,ServerHttpResponse response) {
        if(body==null || !(request instanceof ServletServerHttpRequest servlet)
                || (!publicPath(request.getURI().getPath()) && !journeyPath(request.getURI().getPath())
                        && !savedPlaceRequest(request) && !stampBookPath(request.getURI().getPath()))
                || request.getMethod()!=HttpMethod.GET
                || (response instanceof ServletServerHttpResponse r && r.getServletResponse().getStatus()!=200)) return body;
        var raw=servlet.getServletRequest();
        String selected=raw.getParameter("language");
        if(selected==null) selected=raw.getParameter("locale");
        String locale=ApiLocaleFilter.resolve(selected,raw.getHeader("Accept-Language"));
        if ("ko".equals(locale)) return body;
        JsonNode tree=mapper.valueToTree(body);
        if(!(tree instanceof ObjectNode root)) return body;
        var slots=new ArrayList<Slot>();
        if(savedPlaceRequest(request)) {
            for(var item : root.path("items")) if(item instanceof ObjectNode object && "PLACE".equals(item.path("resourceType").asText()))
                for(String field : List.of("name","regionName"))
                    if(item.path(field).isTextual() && KOREAN.matcher(item.path(field).asText()).find())
                        slots.add(new Slot(object,field,item.path(field).asText()));
        } else if(stampBookPath(request.getURI().getPath())) {
            for(var item : root.path("stamps")) if(item instanceof ObjectNode object)
                for(String field : List.of("name","description","conditionLabel"))
                    if(item.path(field).isTextual() && KOREAN.matcher(item.path(field).asText()).find())
                        slots.add(new Slot(object,field,item.path(field).asText()));
        } else if(journeyPath(request.getURI().getPath())) collectJourney(root,slots); else collect(root,slots);
        if (request.getURI().getPath().matches("/api/v1/odii/stories/[^/]+")) {
            for (var line : root.path("transcript")) {
                var text = line.path("text");
                if (line instanceof ObjectNode object && text.isTextual() && KOREAN.matcher(text.asText()).find())
                    slots.add(new Slot(object, "text", text.asText()));
            }
        }
        if(slots.isEmpty()) return body;
        // Resolve reviewed titles before both cache lookup and asynchronous translation.
        // A translated title can legitimately change digits. Numeric fact checks still apply elsewhere.
        var unresolved = new ArrayList<Slot>();
        for (var slot : slots) {
            var title = CatalogWorkTitles.lookup(slot.parent(), slot.field(), slot.text(), locale);
            if (title == null) unresolved.add(slot);
            else slot.replace(title);
        }
        var texts = unresolved.stream().map(Slot::text).toList();
        String path=request.getURI().getPath();
        boolean interactive=path.startsWith("/api/v1/map/info/") || path.equals("/api/v1/discovery/places");
        Map<String, String> translated = texts.isEmpty() ? Map.of() : localizer.translate(texts,locale,interactive);
        int changed=0;
        for(var slot : unresolved) {
            String value=translated.get(slot.text());
            if(value!=null) { slot.replace(value); changed++; }
        }
        boolean machineTranslated = changed > 0;
        changed += slots.size() - unresolved.size();
        root.set("contentLocalization",mapper.createObjectNode().put("requestedLocale",locale)
                .put("sourceLocale","ko").put("machineTranslated",machineTranslated)
                .put("status",changed==slots.size() ? "COMPLETE" : changed==0 ? "UNAVAILABLE" : "PARTIAL")
                .put("translatedFields",changed).put("totalFields",slots.size()));
        response.getHeaders().set(HttpHeaders.CONTENT_LANGUAGE,changed==slots.size() ? locale : changed==0 ? "ko" : locale+", ko");
        response.getHeaders().add(HttpHeaders.VARY,HttpHeaders.ACCEPT_LANGUAGE);
        // Plain collections serialize consistently through Jackson 2 and Jackson 3 converters.
        return mapper.convertValue(root,Map.class);
    }
    private static void collectJourney(JsonNode node,List<Slot> slots) {
        if(node.isObject()) {
            var board=node.path("board");
            for(var resource : board.path("resources"))
                if("PLACE".equals(resource.path("ref").path("type").asText())) collect(resource,slots);
            node.fields().forEachRemaining(entry -> { if(!"board".equals(entry.getKey()) && entry.getValue().isContainerNode()) collectJourney(entry.getValue(),slots); });
        } else if(node.isArray()) node.forEach(item -> collectJourney(item,slots));
    }
    private record Slot(JsonNode parent,String field,String text) {
        void replace(String value) {
            if(parent instanceof ObjectNode object) object.put(field,value);
            else ((ArrayNode)parent).set(Integer.parseInt(field),TextNode.valueOf(value));
        }
    }
    private static void collect(JsonNode node,List<Slot> slots) {
        if(node instanceof ObjectNode object) {
            object.fields().forEachRemaining(entry -> {
                String key=entry.getKey();
                // Region group labels are stable lookup keys for deployed audio clients.
                if ("label".equals(key) && object.path("regionCodes").isArray()) return;
                if(EXCLUDED.contains(key) || key.toLowerCase(java.util.Locale.ROOT).contains("review") || key.toLowerCase(java.util.Locale.ROOT).contains("blog")) return;
                var value=entry.getValue();
                if(FIELDS.contains(entry.getKey()) && value.isTextual() && KOREAN.matcher(value.asText()).find())
                    slots.add(new Slot(object,entry.getKey(),value.asText()));
                else if(value instanceof ArrayNode array && TEXT_ARRAYS.contains(key)) {
                    for(int i=0;i<array.size();i++) {
                        var item=array.get(i);
                        if(item.isTextual() && KOREAN.matcher(item.asText()).find()) slots.add(new Slot(array,Integer.toString(i),item.asText()));
                        else if(item.isContainerNode()) collect(item,slots);
                    }
                }
                else if(value.isContainerNode()) collect(value,slots);
            });
        } else if(node.isArray()) node.forEach(item -> collect(item,slots));
    }
}

