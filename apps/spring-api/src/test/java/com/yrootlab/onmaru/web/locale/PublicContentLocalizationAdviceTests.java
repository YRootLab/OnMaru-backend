package com.yrootlab.onmaru.web.locale;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.http.*;
import org.springframework.http.server.*;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyCollection;

class PublicContentLocalizationAdviceTests {
    private final ObjectMapper mapper=new ObjectMapper();

    @org.springframework.web.bind.annotation.RestController
    static class CatalogController {
        @org.springframework.web.bind.annotation.GetMapping("/api/v1/home/curated-courses")
        Map<String,Object> courses() { return Map.of("items",List.of(Map.of("name","조용한 한옥","audioTitle","함라 한옥마을","placeId","p1"))); }
    }

    @Test void jackson3HttpResponseActuallyRunsLocalizationAndSerializesPlainJson() throws Exception {
        var translator=mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of("조용한 한옥","Quiet Hanok","함라 한옥마을","Hamra Hanok Village"));
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new CatalogController())
            .setControllerAdvice(new PublicContentLocalizationAdvice(translator,mapper))
            .setMessageConverters(new org.springframework.http.converter.json.JacksonJsonHttpMessageConverter())
            .build();
        var response=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .get("/api/v1/home/curated-courses").header("Accept-Language","en")).andReturn().getResponse();
        assertEquals(200,response.getStatus());
        var json=mapper.readTree(response.getContentAsString());
        assertEquals("Quiet Hanok",json.at("/items/0/name").asText());
        assertEquals("p1",json.at("/items/0/placeId").asText());
        assertEquals("Hamra Hanok Village",json.at("/items/0/audioTitle").asText());
        assertEquals("COMPLETE",json.at("/contentLocalization/status").asText());
        assertEquals("en",response.getHeader("Content-Language"));
    }

    @Test void translatesPublicFieldsWithoutChangingIdentityOrSourceAudio() throws Exception {
        var translator=mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of("서울","Seoul","조용한 한옥","Quiet Hanok"));
        var advice=new PublicContentLocalizationAdvice(translator,mapper);
        var request=new MockHttpServletRequest("GET","/api/v1/home/curated-courses");
        request.addHeader("Accept-Language","en");
        var response=new MockHttpServletResponse();
        var original=mapper.readTree("{\"items\":[{\"id\":\"원문-ID\",\"name\":\"조용한 한옥\",\"regionName\":\"서울\",\"language\":\"ko-KR\",\"lat\":37.5}]}");
        var result=mapper.valueToTree(advice.beforeBodyWrite(original,null,MediaType.APPLICATION_JSON,
                MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(request),new ServletServerHttpResponse(response)));
        assertEquals("Quiet Hanok",result.at("/items/0/name").asText());
        assertEquals("원문-ID",result.at("/items/0/id").asText());
        assertEquals("ko-KR",result.at("/items/0/language").asText());
        assertEquals(37.5,result.at("/items/0/lat").asDouble());
        assertEquals("COMPLETE",result.at("/contentLocalization/status").asText());
        assertEquals("en",response.getHeader("Content-Language"));
        assertEquals("조용한 한옥",original.at("/items/0/name").asText());
    }

    @Test void explicitKoreanAndPrivateEndpointsNeverCallTranslation() {
        var translator=mock(PublicContentLocalizer.class);
        var advice=new PublicContentLocalizationAdvice(translator,mapper);
        var request=new MockHttpServletRequest("GET","/api/v1/hanoks");
        request.addHeader("Accept-Language","en");
        request.setParameter("language","ko-KR");
        var body=Map.of("name","한옥");
        assertSame(body,advice.beforeBodyWrite(body,null,MediaType.APPLICATION_JSON,MappingJackson2HttpMessageConverter.class,
                new ServletServerHttpRequest(request),new ServletServerHttpResponse(new MockHttpServletResponse())));
        verifyNoInteractions(translator);
        assertFalse(PublicContentLocalizationAdvice.publicPath("/api/v1/members/me"));
        assertFalse(PublicContentLocalizationAdvice.publicPath("/api/v1/community/reviews"));
        assertFalse(PublicContentLocalizationAdvice.publicPath("/api/v1/admin/users"));
    }

    @Test void journeyTranslationOnlyUsesPublicPlaceResourceText() throws Exception {
        var translator=mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of("공개 한옥","Public Hanok"));
        var advice=new PublicContentLocalizationAdvice(translator,mapper);
        var request=new MockHttpServletRequest("GET","/api/v1/explorations/5793cddf-bfc7-478a-b43c-988afcbe388c");
        request.addHeader("Accept-Language","en");
        var body=mapper.readTree("{\"title\":\"개인 질문\",\"board\":{\"querySummary\":\"개인 조건\",\"resources\":[{\"ref\":{\"type\":\"PLACE\",\"id\":\"p1\"},\"title\":\"공개 한옥\"}]}}");
        ((com.fasterxml.jackson.databind.node.ObjectNode)body.at("/board/resources/0")).putObject("reviews").put("description","후기 원문");
        var result=mapper.valueToTree(advice.beforeBodyWrite(body,null,MediaType.APPLICATION_JSON,
            MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(request),
            new ServletServerHttpResponse(new MockHttpServletResponse())));
        assertEquals("개인 질문",result.path("title").asText());
        assertEquals("Public Hanok",result.at("/board/resources/0/title").asText());
        verify(translator).translate(List.of("공개 한옥"),"en",false);
    }

    @Test void savedPlacesTranslateOnlyCanonicalNameAndRegion() throws Exception {
        var translator=mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of("공개 한옥","Public Hanok","서울","Seoul"));
        var advice=new PublicContentLocalizationAdvice(translator,mapper);
        var request=new MockHttpServletRequest("GET","/api/v1/saved-resources");
        request.setParameter("type","PLACE");
        request.addHeader("Accept-Language","en");
        var body=mapper.createObjectNode();
        var item=body.putArray("items").addObject().put("resourceType","PLACE").put("name","공개 한옥").put("regionName","서울").put("description","개인 메모");
        var result=mapper.valueToTree(advice.beforeBodyWrite(body,null,MediaType.APPLICATION_JSON,
            MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(request),
            new ServletServerHttpResponse(new MockHttpServletResponse())));
        assertEquals("Public Hanok",result.at("/items/0/name").asText());
        assertEquals("개인 메모",result.at("/items/0/description").asText());
        assertEquals("공개 한옥",item.path("name").asText());
        verify(translator).translate(List.of("공개 한옥","서울"),"en",false);
    }

    @Test void failuresRetainOriginalAndReportUnavailability() {
        var translator=mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of());
        var advice=new PublicContentLocalizationAdvice(translator,mapper);
        var request=new MockHttpServletRequest("GET","/api/v1/hanoks");
        request.addHeader("Accept-Language","en");
        var result=mapper.valueToTree(advice.beforeBodyWrite(Map.of("name","한옥"),null,
                MediaType.APPLICATION_JSON,MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(request),
                new ServletServerHttpResponse(new MockHttpServletResponse())));
        assertEquals("한옥",result.path("name").asText());
        assertEquals("UNAVAILABLE",result.at("/contentLocalization/status").asText());
    }

    @Test void preservesAudioRegionKeysAndTranslatesOnlyEpisodeTranscriptText() {
        var translator = mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(),eq("en"),anyBoolean())).thenReturn(Map.of("서울","Seoul"));
        var request = new MockHttpServletRequest("GET","/api/v1/odii/stories/episode");
        request.addParameter("language","en-US");
        var response = new MockHttpServletResponse();
        var body = Map.of("transcript", List.of(Map.of("text","서울","startTimeSeconds",3)),
                "groups", List.of(Map.of("label","서울","regionCodes",List.of("11"))));
        var advice = new PublicContentLocalizationAdvice(translator,mapper);
        var actual = (Map<?,?>) advice.beforeBodyWrite(body,null,MediaType.APPLICATION_JSON,
                MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(request),new ServletServerHttpResponse(response));
        assertEquals(body.get("groups"),actual.get("groups"));
        assertEquals(List.of(Map.of("text","Seoul","startTimeSeconds",3)),actual.get("transcript"));
    }

    @Test void multilingualCacheAndResponseAreIsolated() {
        var translator = mock(PublicContentLocalizer.class);
        var advice = new PublicContentLocalizationAdvice(translator,mapper);
        for (String locale : List.of("ja","zh")) {
            var req = new MockHttpServletRequest("GET","/api/v1/hanoks");
            req.addParameter("locale",locale);
            var res = new MockHttpServletResponse();
            String name = locale.equals("ja") ? "ソウル" : "首尔";
            when(translator.translate(List.of("서울"),locale,false)).thenReturn(Map.of("서울",name));
            var actual = (Map<?,?>) advice.beforeBodyWrite(Map.of("name","서울"),null,MediaType.APPLICATION_JSON,
                    MappingJackson2HttpMessageConverter.class,new ServletServerHttpRequest(req),new ServletServerHttpResponse(res));
            assertEquals(name,actual.get("name"));
            assertEquals(locale,res.getHeader("Content-Language"));
            assertNotEquals(PublicContentLocalizer.fingerprint("서울"),PublicContentLocalizer.fingerprint("서울",locale));
        }
    }

    @Test void translatesStampCatalogAndStampBookPublicFieldsOnly() throws Exception {
        var translator = mock(PublicContentLocalizer.class);
        when(translator.translate(anyCollection(), eq("zh"), anyBoolean())).thenReturn(Map.of(
                "첫 발걸음", "第一步",
                "첫 한옥 방문을 기념합니다", "纪念首次探访韩屋",
                "한옥 1곳 방문", "探访1处韩屋"));
        var advice = new PublicContentLocalizationAdvice(translator, mapper);

        var catalogReq = new MockHttpServletRequest("GET", "/api/v1/stamps");
        catalogReq.addHeader("Accept-Language", "zh");
        var catalogRes = new MockHttpServletResponse();
        var catalogBody = mapper.readTree("{\"schemaVersion\":\"1.2\",\"stamps\":[{\"code\":\"FIRST_STEP\",\"name\":\"첫 발걸음\",\"description\":\"첫 한옥 방문을 기념합니다\",\"conditionLabel\":\"한옥 1곳 방문\",\"sealText\":\"초\"}]}");
        var catalogResult = mapper.valueToTree(advice.beforeBodyWrite(catalogBody, null, MediaType.APPLICATION_JSON,
                MappingJackson2HttpMessageConverter.class, new ServletServerHttpRequest(catalogReq), new ServletServerHttpResponse(catalogRes)));
        assertEquals("第一步", catalogResult.at("/stamps/0/name").asText());
        assertEquals("探访1处韩屋", catalogResult.at("/stamps/0/conditionLabel").asText());
        assertEquals("초", catalogResult.at("/stamps/0/sealText").asText());
        assertEquals("zh", catalogRes.getHeader("Content-Language"));

        var bookReq = new MockHttpServletRequest("GET", "/api/v1/me/stamp-book");
        bookReq.addHeader("Accept-Language", "zh");
        var bookRes = new MockHttpServletResponse();
        var bookBody = mapper.readTree("{\"schemaVersion\":\"1.2\",\"summary\":{\"collectedCount\":1,\"totalCount\":12},\"stamps\":[{\"code\":\"FIRST_STEP\",\"name\":\"첫 발걸음\",\"description\":\"첫 한옥 방문을 기념합니다\",\"conditionLabel\":\"한옥 1곳 방문\",\"sealText\":\"초\",\"triggerPlaceId\":\"p-1\"}]}");
        var bookResult = mapper.valueToTree(advice.beforeBodyWrite(bookBody, null, MediaType.APPLICATION_JSON,
                MappingJackson2HttpMessageConverter.class, new ServletServerHttpRequest(bookReq), new ServletServerHttpResponse(bookRes)));
        assertEquals("第一步", bookResult.at("/stamps/0/name").asText());
        assertEquals("探访1处韩屋", bookResult.at("/stamps/0/conditionLabel").asText());
        assertEquals("초", bookResult.at("/stamps/0/sealText").asText());
        assertEquals("p-1", bookResult.at("/stamps/0/triggerPlaceId").asText());

        assertFalse(PublicContentLocalizationAdvice.publicPath("/api/v1/stamps/leaderboard"));
        assertTrue(PublicContentLocalizationAdvice.publicPath("/api/stories"));
        assertTrue(PublicContentLocalizationAdvice.publicPath("/api/stories/nearby"));
        assertTrue(PublicContentLocalizationAdvice.publicPath("/api/recommendation"));
        assertTrue(PublicContentLocalizationAdvice.publicPath("/api/map/places"));
    }

    @Test void catalogTitlesDoNotNeedWarmCacheOrMachineTranslation() throws Exception {
        var translator = mock(PublicContentLocalizer.class);
        var advice = new PublicContentLocalizationAdvice(translator, mapper);
        var original = mapper.readTree("""
                {"items":[
                  {"featuredRelation":{"workId":"a48fcfc4-4383-ff7e-4325-d688698e2d0e","workTitle":"신데렐라와 네 명의 기사"}},
                  {"featuredRelation":{"workId":"84717a37-e85d-dade-3287-84e0fad2aec7","workTitle":"달의 연인 - 보보경심 려"}},
                  {"featuredRelation":{"workId":"7490c317-717a-cfae-792f-9a60312ed45c","workTitle":"1박2일 시즌4"}}
                ]}
                """);
        for (String locale : List.of("ja", "zh", "en", "ja", "zh")) {
            var request = new MockHttpServletRequest("GET", "/api/v1/discovery/places");
            request.addHeader("Accept-Language", locale);
            var response = new MockHttpServletResponse();
            var result = mapper.valueToTree(advice.beforeBodyWrite(original, null, MediaType.APPLICATION_JSON,
                    MappingJackson2HttpMessageConverter.class, new ServletServerHttpRequest(request),
                    new ServletServerHttpResponse(response)));
            assertEquals("COMPLETE", result.at("/contentLocalization/status").asText());
            assertEquals(3, result.at("/contentLocalization/translatedFields").asInt());
            assertFalse(result.at("/contentLocalization/machineTranslated").asBoolean());
            assertEquals(locale, response.getHeader("Content-Language"));
            if ("ja".equals(locale)) {
                assertEquals("シンデレラと4人の騎士", result.at("/items/0/featuredRelation/workTitle").asText());
                assertEquals("麗〈レイ〉〜花萌ゆる8人の皇子たち〜", result.at("/items/1/featuredRelation/workTitle").asText());
            }
            if ("zh".equals(locale)) assertEquals("两天一夜 第四季", result.at("/items/2/featuredRelation/workTitle").asText());
        }
        verifyNoInteractions(translator);
        var relation = original.at("/items/2/featuredRelation");
        assertEquals("1박2일 시즌4", relation.path("workTitle").asText());
        assertNull(CatalogWorkTitles.lookup(relation, "name", "1박2일 시즌4", "zh"));
        assertNull(CatalogWorkTitles.lookup(relation, "workTitle", "1박2일 시즌5", "zh"));
        assertNull(CatalogWorkTitles.lookup(original, "workTitle", "1박2일 시즌4", "zh"));
    }

    @Test void unknownTitlesKeepTheCacheMissContractAndCanBeFilledLater() throws Exception {
        var translator = mock(PublicContentLocalizer.class);
        when(translator.translate(List.of("새 작품"), "zh", true))
                .thenReturn(Map.of()).thenReturn(Map.of("새 작품", "新作品"));
        var advice = new PublicContentLocalizationAdvice(translator, mapper);
        var original = mapper.readTree("""
                {"items":[
                  {"featuredRelation":{"workId":"7490c317-717a-cfae-792f-9a60312ed45c","workTitle":"1박2일 시즌4"}},
                  {"featuredRelation":{"workId":"other","workTitle":"새 작품"}}
                ]}
                """);
        for (boolean hit : List.of(false, true)) {
            var request = new MockHttpServletRequest("GET", "/api/v1/discovery/places");
            request.addHeader("Accept-Language", "zh");
            var response = new MockHttpServletResponse();
            var result = mapper.valueToTree(advice.beforeBodyWrite(original, null, MediaType.APPLICATION_JSON,
                    MappingJackson2HttpMessageConverter.class, new ServletServerHttpRequest(request),
                    new ServletServerHttpResponse(response)));
            assertEquals("两天一夜 第四季", result.at("/items/0/featuredRelation/workTitle").asText());
            assertEquals(hit ? "新作品" : "새 작품", result.at("/items/1/featuredRelation/workTitle").asText());
            assertEquals(hit ? "COMPLETE" : "PARTIAL", result.at("/contentLocalization/status").asText());
            assertEquals(hit, result.at("/contentLocalization/machineTranslated").asBoolean());
            assertEquals(hit ? "zh" : "zh, ko", response.getHeader("Content-Language"));
        }
        verify(translator, times(2)).translate(List.of("새 작품"), "zh", true);
        verifyNoMoreInteractions(translator);
    }
}
