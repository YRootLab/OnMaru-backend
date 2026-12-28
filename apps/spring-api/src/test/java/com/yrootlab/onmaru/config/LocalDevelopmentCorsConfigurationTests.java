package com.yrootlab.onmaru.config;

import com.yrootlab.onmaru.OnMaruApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = OnMaruApplication.class,
        properties = "onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class LocalDevelopmentCorsConfigurationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void allowsPlannerAndLeaseHeadersForCredentialedRequests() throws Exception {
        mockMvc.perform(options("/api/v1/trip-plans/plan/stops/visit/lease")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "DELETE")
                        .header("Access-Control-Request-Headers", "X-CSRF-TOKEN,X-Onmaru-Planner,X-Plan-Session,X-Plan-Lease"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("X-Plan-Session")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("X-Plan-Lease")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("X-Onmaru-Planner")));
    }

    @Test
    void allowsCorsPreflightFromEverySupportedLocalDevelopmentPort() throws Exception {
        for (var port = 3000; port <= 3008; port++) {
            var origin = "http://localhost:" + port;

            mockMvc.perform(options("/api/v1/home/curated-courses")
                            .header("Origin", origin)
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        }
    }

    @Test
    void allowsCorsPreflightFromRenderFrontendForOdiiStories() throws Exception {
        var origin = "https://onmaru-web.onrender.com";

        mockMvc.perform(options("/api/v1/odii/stories")
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void allowsCorsPreflightFromVercelFrontend() throws Exception {
        var origin = "https://onmaru-frontend.vercel.app";

        mockMvc.perform(options("/api/v1/members/me")
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void allowsCorsPreflightFromBothVercelProductionDomains() throws Exception {
        for (var origin : new String[]{"https://www.onmaru.site", "https://onmaru.site"}) {
            mockMvc.perform(options("/api/v1/map/places")
                            .header("Origin", origin)
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        }
    }

    @Test
    void allowsAuthorizationPreflightForAdminMeFromProductionFrontend() throws Exception {
        var origin = "https://www.onmaru.site";

        mockMvc.perform(options("/api/v1/auth/admin/me")
                        .header("Origin", origin)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin))
                .andExpect(header().string(
                        "Access-Control-Allow-Headers",
                        containsStringIgnoringCase("authorization")))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void rejectsCorsPreflightFromOriginsOutsideTheLocalDevelopmentAllowlist() throws Exception {
        mockMvc.perform(options("/api/v1/home/curated-courses")
                        .header("Origin", "http://localhost:3009")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
