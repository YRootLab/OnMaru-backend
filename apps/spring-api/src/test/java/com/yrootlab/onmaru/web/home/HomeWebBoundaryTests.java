package com.yrootlab.onmaru.web.home;

import com.yrootlab.onmaru.OnMaruApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.annotation.DirtiesContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = OnMaruApplication.class, properties = "onmaru.secrets.source=fake")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class HomeWebBoundaryTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesCanonicalHomeResourcesAndSafeCompatibilityAliases() throws Exception {
        mockMvc.perform(get("/api/v1/home/festivals"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.schemaVersion").value("1.2"))
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(get("/api/v1/home/curated-courses"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.schemaVersion").value("1.2"));
        mockMvc.perform(get("/api/home/curated-courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value("1.2"));

        mockMvc.perform(get("/api/v1/home/trending-sounds"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        mockMvc.perform(get("/api/home/trending-sounds"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));

        mockMvc.perform(get("/api/v1/home/popular-regions"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.schemaVersion").value("1.2"));
        mockMvc.perform(get("/api/home/popular-regions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value("1.2"));

        mockMvc.perform(get("/api/v1/home/popular-sounds"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        mockMvc.perform(get("/api/home/popular-sounds"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        mockMvc.perform(get("/api/v1/home/popular-sounds").param("window", "month"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.details.field").value("window"));

        mockMvc.perform(get("/api/v1/home/course-categories"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.schemaVersion").value("1.2"))
                .andExpect(jsonPath("$.items[0].code").value("HANOK_STAY"))
                .andExpect(jsonPath("$.items[0].label").value("한옥 숙박"))
                .andExpect(jsonPath("$.items[0].filterable").value(true));
        mockMvc.perform(get("/api/home/course-categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value("1.2"));
    }

    @Test
    void curatedCoursesPreservePublishedRankingAcrossTheExpandedCategories() throws Exception {
        mockMvc.perform(get("/api/v1/home/curated-courses").param("limit", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].category").value("HANOK"))
                .andExpect(jsonPath("$.items[0].thumbnailUrl")
                        .value("https://tong.visitkorea.or.kr/cms/resource_photo/67/3516667_image3_1.jpg"))
                .andExpect(jsonPath("$.items[3].category").value("HISTORIC_SITE"))
                .andExpect(jsonPath("$.items[9].category").value("NATURE_SITE"))
                .andExpect(jsonPath("$.items[11].category").value("LOCAL_SCENE"))
                .andExpect(jsonPath("$.hasMore").value(true));
    }

    @Test
    void weeklySelectionReturnsOneBoundedSet() throws Exception {
        mockMvc.perform(get("/api/v1/home/curated-courses").param("weekly", "true").param("limit", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.hasMore").value(false));
        mockMvc.perform(get("/api/v1/home/curated-courses").param("weekly", "true").param("cursor", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void curatedCoursesReturnMoreThanTwentyPublishedCards() throws Exception {
        mockMvc.perform(get("/api/v1/home/curated-courses").param("limit", "25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(25))
                .andExpect(jsonPath("$.hasMore").value(true));
    }

    @Test
    void curatedCoursesCanFilterEachNewHomeCategory() throws Exception {
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "HISTORIC_SITE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("HISTORIC_SITE"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "NATURE_SITE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("NATURE_SITE"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "CULTURE_ART"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("CULTURE_ART"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "HANOK_STAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("HANOK_STAY"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "TRADITIONAL_FOOD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("TRADITIONAL_FOOD"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "LOCAL_SCENE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[*].category").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("LOCAL_SCENE"))));
        mockMvc.perform(get("/api/v1/home/curated-courses")
                        .param("category", "LEISURE_ACTIVITY"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CURSOR_INVALID"));
    }
}
