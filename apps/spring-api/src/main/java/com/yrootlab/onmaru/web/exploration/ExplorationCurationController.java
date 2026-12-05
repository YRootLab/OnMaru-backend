package com.yrootlab.onmaru.web.exploration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yrootlab.onmaru.config.secrets.SecretProvider;
import com.yrootlab.onmaru.integration.ai.AiIntegrationProperties;
import com.yrootlab.onmaru.integration.ai.security.InternalAiOperationHeadersFactory;
import com.yrootlab.onmaru.journey.exploration.ExplorationService;
import com.yrootlab.onmaru.journey.exploration.ExplorationRunStatus;
import com.yrootlab.onmaru.journey.worker.plan.AiJourneyContracts.CallContext;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.CurrentVersions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Presentation-only curation narrative for the latest completed run: ranked taste titles, vibe tags,
 * "who it suits", highlights and optional blog reviews. It never changes which places were recommended;
 * it only describes places Spring already validated and persisted on the board.
 */
@Tag(name = "04. AI 여정 탐색 (Journey & AI)")
@RestController
class ExplorationCurationController {
    private static final Logger log = LoggerFactory.getLogger(ExplorationCurationController.class);
    private static final int CACHE_LIMIT = 500;

    private final ExplorationService explorationService;
    private final ExplorationActorResolver actorResolver;
    private final ExplorationSnapshotHydrator snapshotHydrator;
    private final ObjectMapper mapper;
    private final AiIntegrationProperties properties;
    private final InternalAiOperationHeadersFactory headers;
    private final ObjectProvider<CurrentVersions> currentVersions;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build();
    private final Map<UUID, JsonNode> cache = new ConcurrentHashMap<>();
    private final Clock clock;

    ExplorationCurationController(
            ExplorationService explorationService,
            ExplorationActorResolver actorResolver,
            ExplorationSnapshotHydrator snapshotHydrator,
            ObjectProvider<ObjectMapper> mapper,
            AiIntegrationProperties properties,
            SecretProvider secrets,
            ObjectProvider<CurrentVersions> currentVersions,
            Clock clock) {
        this.explorationService = explorationService;
        this.actorResolver = actorResolver;
        this.snapshotHydrator = snapshotHydrator;
        this.mapper = mapper.getIfAvailable(ObjectMapper::new);
        this.properties = properties;
        this.headers = new InternalAiOperationHeadersFactory(secrets, clock);
        this.currentVersions = currentVersions;
        this.clock = clock;
    }

    @Operation(summary = "여정 결과 큐레이션 서술 조회",
            description = "최신 run의 추천 장소에 대해 순위별 취향·분위기·이런 분께·하이라이트와 도입/비교 서술, 블로그 후기를 반환합니다. 추천 장소 자체는 바꾸지 않습니다.")
    @GetMapping("/api/v1/explorations/{explorationId}/runs/{runId}/curation")
    ResponseEntity<Map<String, Object>> curation(
            @PathVariable UUID explorationId,
            @PathVariable UUID runId,
            @RequestParam(name = "query", required = false) String query,
            @Parameter(hidden = true) @CookieValue(name = "__Host-onmaru-session", required = false) String sessionToken,
            @Parameter(hidden = true) @CookieValue(name = ExplorationActorResolver.GUEST_COOKIE, required = false) String guestToken) {
        var actor = actorResolver.resolve(sessionToken, guestToken).actor();
        var run = explorationService.getRun(actor, explorationId, runId);
        var snapshot = explorationService.get(actor, explorationId);
        if (run.status() != ExplorationRunStatus.COMPLETED || snapshot.run() == null
                || !runId.equals(snapshot.run().id()) || snapshot.board() == null) return ok(empty());
        var cached = cache.get(runId);
        if (cached != null) return ok(cached);

        JsonNode board = mapper.valueToTree(snapshotHydrator.hydrate(snapshot).board());
        ArrayNode places = placesFrom(board);
        if (places.isEmpty()) {
            log.info("journey curation skipped: no board places run={}", runId);
            return ok(empty());
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("runId", runId.toString());
        body.put("query", clip(query == null || query.isBlank() ? text(board, "querySummary", "여행 추천") : query, 500));
        body.set("places", places);
        try {
            String revision = currentVersions.getIfAvailable() == null ? "unknown" : currentVersions.getObject().current().corpusRevision();
            var context = new CallContext(UUID.randomUUID().toString(), runId,
                    UUID.randomUUID().toString().replace("-", ""), clock.instant().plusSeconds(25));
            var builder = HttpRequest.newBuilder(properties.baseUrl().resolve("/internal/v1/journey/curate"))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body)));
            headers.headers(InternalAiOperationHeadersFactory.Operation.PLAN, context, revision).forEach(builder::header);
            HttpResponse<byte[]> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body().length > 262_144) {
                log.warn("journey curation AI status={} run={}", response.statusCode(), runId);
                return ok(empty());
            }
            JsonNode result = mapper.readTree(response.body());
            if (result.path("generated").asBoolean(false)) {
                if (cache.size() >= CACHE_LIMIT) cache.clear();
                cache.put(runId, result);
            }
            return ok(result);
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("journey curation unavailable: {}", exception.getClass().getSimpleName());
            return ok(empty());
        }
    }

    private ArrayNode placesFrom(JsonNode board) {
        ArrayNode out = mapper.createArrayNode();
        Map<String, String> reasons = new LinkedHashMap<>();
        for (JsonNode candidate : board.path("candidates")) {
            String id = candidate.path("placeRef").path("id").asText("");
            String reason = candidate.path("reason").asText("");
            if (!id.isBlank() && !reason.isBlank()) reasons.put(id, reason);
        }
        for (JsonNode resource : board.path("resources")) {
            if (!"PLACE".equals(resource.path("ref").path("type").asText())) continue;
            if (out.size() >= 5) break;
            String id = resource.path("ref").path("id").asText("");
            if (id.isBlank()) continue;
            ObjectNode place = mapper.createObjectNode();
            place.put("placeId", clip(id, 128));
            place.put("title", clip(text(resource, "title", id), 200));
            place.put("category", clip(text(resource, "category", ""), 80));
            place.put("address", clip(text(resource, "address", ""), 300));
            place.put("summary", clip(text(resource, "summary", ""), 4000));
            ArrayNode details = place.putArray("details");
            for (JsonNode highlight : resource.path("highlights")) {
                if (details.size() >= 6) break;
                String value = clip(highlight.asText(""), 500);
                if (!value.isBlank()) details.add(value);
            }
            ArrayNode r = place.putArray("reasons");
            if (reasons.containsKey(id)) r.add(clip(reasons.get(id), 800));
            out.add(place);
        }
        return out;
    }

    private JsonNode empty() {
        ObjectNode node = mapper.createObjectNode();
        node.put("intro", "");
        node.put("closing", "");
        node.putArray("places");
        node.putObject("reviews");
        node.put("generated", false);
        return node;
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.path(field);
        return value.isTextual() && !value.asText().isBlank() ? value.asText() : fallback;
    }

    private static String clip(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> ok(JsonNode body) {
        // Return plain collections: the web layer's JSON converter does not serialize Jackson 2 tree nodes.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(mapper.convertValue(body, Map.class));
    }
}
