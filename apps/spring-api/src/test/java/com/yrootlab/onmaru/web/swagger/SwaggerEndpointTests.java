package com.yrootlab.onmaru.web.swagger;

import com.yrootlab.onmaru.OnMaruApplication;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.core.util.Yaml;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = {OnMaruApplication.class},
        properties = "onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class SwaggerEndpointTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("탐색 생성 OpenAPI는 저장 여정 CreateRequest와 충돌하지 않고 정본 요청 필드를 노출한다")
    void explorationCreateRequestMatchesCanonicalJourneyContract() throws Exception {
        var runtime = runtimeOpenApi();
        var canonical = canonicalJourneyOpenApi();
        var runtimeSchema = runtime.at("/paths/~1api~1v1~1explorations/post/requestBody/content/application~1json/schema");
        var canonicalSchema = canonical.at("/paths/~1explorations/post/requestBody/content/application~1json/schema");

        assertThat(canonicalSchema.path("$ref").asText())
                .isEqualTo("#/components/schemas/CreateExplorationRequest");
        assertThat(runtimeSchema.path("$ref").asText()).isEqualTo(canonicalSchema.path("$ref").asText());
        var expectedProperties = resolveSchema(canonical, canonicalSchema).path("properties");
        var actualProperties = resolveSchema(runtime, runtimeSchema).path("properties");
        assertThat(propertyNames(expectedProperties)).containsExactlyInAnyOrder("query", "locale", "regionCode");
        assertThat(propertyNames(actualProperties))
                .containsExactlyInAnyOrderElementsOf(propertyNames(expectedProperties));
        for (var field : propertyNames(expectedProperties)) {
            assertThat(actualProperties.path(field).path("type").asText()).as("request type for %s", field)
                    .isEqualTo("string");
        }
    }

    @Test
    @DisplayName("탐색 생성 202 OpenAPI는 정본 RunAccepted의 식별자와 복구 URL을 노출한다")
    void explorationAcceptedResponseMatchesCanonicalJourneyContract() throws Exception {
        var runtime = runtimeOpenApi();
        var canonical = canonicalJourneyOpenApi();
        var canonicalSchema = canonical.at("/paths/~1explorations/post/responses/202/content/application~1json/schema");
        assertThat(canonicalSchema.path("$ref").asText()).isEqualTo("#/components/schemas/RunAccepted");
        var expected = resolveSchema(canonical, canonicalSchema);
        var content = runtime.at("/paths/~1api~1v1~1explorations/post/responses/202/content");
        // Springdoc infers */* when the MVC handler has no explicit produces value.
        var mediaType = content.has("application/json") ? content.path("application/json") : content.path("*/*");
        var actual = resolveSchema(runtime, mediaType.path("schema"));

        for (var field : List.of("explorationId", "runId", "runUrl", "eventsUrl", "snapshotUrl")) {
            assertThat(expected.path("required")).contains(Json.mapper().valueToTree(field));
            assertThat(actual.path("properties").has(field)).as("202 response field %s", field).isTrue();
            assertThat(actual.path("properties").path(field).path("type").asText())
                    .as("202 response type for %s", field)
                    .isEqualTo(expected.path("properties").path(field).path("type").asText());
            assertThat(actual.path("properties").path(field).path("format").asText())
                    .as("202 response format for %s", field)
                    .isEqualTo(expected.path("properties").path(field).path("format").asText());
        }
    }

    private JsonNode runtimeOpenApi() throws Exception {
        var response = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return Json.mapper().readTree(response);
    }

    private JsonNode canonicalJourneyOpenApi() throws Exception {
        return Yaml.mapper().readTree(Path.of("..", "..", "docs", "contracts", "openapi", "journey.openapi.yaml").toFile());
    }

    private JsonNode resolveSchema(JsonNode document, JsonNode schema) {
        var ref = schema.path("$ref").asText();
        assertThat(ref).startsWith("#/components/schemas/");
        var resolved = document.at(ref.substring(1));
        assertThat(resolved.isMissingNode()).as("schema %s must exist", ref).isFalse();
        return resolved;
    }

    private List<String> propertyNames(JsonNode properties) {
        var names = new ArrayList<String>();
        properties.fieldNames().forEachRemaining(names::add);
        return names;
    }

    @Test
    @DisplayName("Swagger OpenAPI JSON 문서 엔드포인트(/v3/api-docs)가 200 OK와 올바른 메타데이터를 반환한다")
    void openApiDocsEndpointReturnsValidSpec() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.info.title").value("OnMaru Backend REST API"))
                .andExpect(jsonPath("$.info.version").value("v1.0.0"))
                .andExpect(jsonPath("$.paths['/api/v1/health'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/health'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/home/curated-courses']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/home/popular-regions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/home/trending-sounds']").exists())
                .andExpect(jsonPath("$.paths['/api/home/curated-courses']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/home/popular-regions']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/home/trending-sounds']").doesNotExist());
    }

    @Test
    @DisplayName("Swagger UI HTML 리다이렉트 및 인덱스 페이지가 정상 제공된다")
    void swaggerUiHtmlAccessible() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
