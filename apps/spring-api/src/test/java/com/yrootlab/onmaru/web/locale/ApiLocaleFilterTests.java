package com.yrootlab.onmaru.web.locale;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;

class ApiLocaleFilterTests {
    @Test void queryTakesPriorityAndNormalizesRegionalTags() {
        assertThat(ApiLocaleFilter.resolve("ja-JP", "en;q=1")).isEqualTo("ja");
        assertThat(ApiLocaleFilter.resolve("zh-CN", null)).isEqualTo("zh");
    }
    @Test void headerUsesQualityAndInvalidInputFallsBack() {
        assertThat(ApiLocaleFilter.resolve(null, "ja;q=0.2,en;q=0.9")).isEqualTo("en");
        assertThat(ApiLocaleFilter.resolve(null, "zh")).isEqualTo("zh");
        assertThat(ApiLocaleFilter.resolve(null, "zh-Hans,en;q=0.5")).isEqualTo("zh");
        assertThat(ApiLocaleFilter.resolve(null, "zh-CN")).isEqualTo("zh");
        assertThat(ApiLocaleFilter.resolve(null, "ja")).isEqualTo("ja");
        assertThat(ApiLocaleFilter.resolve(null, "en;q=invalid")).isEqualTo("ko");
        assertThat(ApiLocaleFilter.resolve("fr", "en")).isEqualTo("ko");
        assertThat(ApiLocaleFilter.resolve(null, null)).isEqualTo("ko");
    }
    @Test void languagePreferenceReachesLegacyContentEndpoints() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/odii/stories");
        request.addHeader("Accept-Language", "en");
        new ApiLocaleFilter().doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertThat(req.getParameter("language")).isEqualTo("en-US");
            assertThat(req.getParameterMap().get("language")).containsExactly("en-US");
        });
        request.addParameter("language", "ko-KR");
        new ApiLocaleFilter().doFilter(request, new MockHttpServletResponse(), (req, res) ->
                assertThat(req.getParameter("language")).isEqualTo("ko-KR"));
    }

    @Test void capturesPreferenceWithoutAdvertisingTranslatedContent() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/home/course-categories");
        request.addParameter("locale", "en");
        var response = new MockHttpServletResponse();
        new ApiLocaleFilter().doFilter(request, response, (req, res) ->
                assertThat(req.getAttribute(ApiLocaleFilter.ATTRIBUTE)).isEqualTo("en"));
        assertThat(response.getHeader("Content-Language")).isNull();
    }
}
