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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    // Rich per-place narratives plus optional grounding sources/search entry points (AI #196).
    private static final int MAX_AI_RESPONSE_BYTES = 1_048_576;

    private final ExplorationService explorationService;
    private final ExplorationActorResolver actorResolver;
    private final ExplorationSnapshotHydrator snapshotHydrator;
    private final ObjectMapper mapper;
    private final AiIntegrationProperties properties;
    private final InternalAiOperationHeadersFactory headers;
    private final ObjectProvider<CurrentVersions> currentVersions;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build();
    private final Map<String, JsonNode> cache = new ConcurrentHashMap<>();
    private final Clock clock;
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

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
            description = "최신 run의 추천 장소에 대해 사용자 질문에 맞춘 깊이 있는 장소별 서술(취향·이유·이야기 문단·경험·방문 전 확인할 점·인근 맥락·선택적 검색 출처)과 도입/비교 서술, 블로그 후기를 반환합니다. 추천 장소 자체는 바꾸지 않습니다.")
    @GetMapping("/api/v1/explorations/{explorationId}/runs/{runId}/curation")
    ResponseEntity<Map<String, Object>> curation(
            @PathVariable UUID explorationId,
            @PathVariable UUID runId,
            @RequestParam(name = "query", required = false) String query,
            jakarta.servlet.http.HttpServletRequest request,
            @Parameter(hidden = true) @CookieValue(name = "__Host-onmaru-session", required = false) String sessionToken,
            @Parameter(hidden = true) @CookieValue(name = ExplorationActorResolver.GUEST_COOKIE, required = false) String guestToken) {
        String locale = "en".equals(request.getAttribute(
                com.yrootlab.onmaru.web.locale.ApiLocaleFilter.ATTRIBUTE)) ? "en" : "ko";
        String cacheKey = runId + ":" + locale;
        var actor = actorResolver.resolve(sessionToken, guestToken).actor();
        var run = explorationService.getRun(actor, explorationId, runId);
        var snapshot = explorationService.get(actor, explorationId);
        if (run.status() != ExplorationRunStatus.COMPLETED || snapshot.run() == null
                || !runId.equals(snapshot.run().id()) || snapshot.board() == null) return ok(empty());
        var cached = cache.get(cacheKey);
        if (cached != null) return ok(cached);

        JsonNode board = mapper.valueToTree(snapshotHydrator.hydrate(snapshot).board());
        ArrayNode places = placesFrom(board);
        if (places.isEmpty()) {
            log.info("journey curation skipped: no board places run={}", runId);
            return ok(empty());
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("runId", runId.toString());
        body.put("locale", "en".equals(locale) ? "en" : "ko");
        body.put("query", clip(query == null || query.isBlank() ? text(board, "querySummary", "여행 추천") : query, 500));
        body.set("places", places);
        try {
            String revision = currentVersions.getIfAvailable() == null ? "unknown" : currentVersions.getObject().current().corpusRevision();
            var context = new CallContext(UUID.randomUUID().toString(), runId,
                    UUID.randomUUID().toString().replace("-", ""), clock.instant().plusSeconds(35));
            var builder = HttpRequest.newBuilder(properties.baseUrl().resolve("/internal/v1/journey/curate"))
                    .timeout(Duration.ofSeconds(35))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body)));
            headers.headers(InternalAiOperationHeadersFactory.Operation.PLAN, context, revision).forEach(builder::header);
            HttpResponse<byte[]> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body().length > MAX_AI_RESPONSE_BYTES) {
                log.warn("journey curation AI status={} run={}", response.statusCode(), runId);
                return ok(empty());
            }
            ObjectNode result = (ObjectNode) mapper.readTree(response.body());
            var valid = mapper.createArrayNode();
            for (var item : result.path("places")) acceptPlace(places, valid, item);
            result.set("places", valid);
            ObjectNode metadata = summary(places, valid, result);
            metadata.remove("places");
            result.setAll(metadata);
            if (valid.size() == places.size()) {
                if (cache.size() >= CACHE_LIMIT) cache.clear();
                cache.put(cacheKey, result);
            }
            return ok(result);
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("journey curation unavailable: {}", exception.getClass().getSimpleName());
            return ok(empty());
        }
    }

    @Operation(summary = "여정 결과 큐레이션 서술 스트리밍",
            description = "큐레이션 서술을 SSE로 보냅니다. 이벤트: overview(도입·맺음), place(장소별로 완성되는 즉시), reviews, done. 추천 장소 자체는 바꾸지 않습니다.")
    @GetMapping(path = "/api/v1/explorations/{explorationId}/runs/{runId}/curation/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    ResponseEntity<SseEmitter> curationStream(
            @PathVariable UUID explorationId,
            @PathVariable UUID runId,
            @RequestParam(name = "query", required = false) String query,
            jakarta.servlet.http.HttpServletRequest request,
            @Parameter(hidden = true) @CookieValue(name = "__Host-onmaru-session", required = false) String sessionToken,
            @Parameter(hidden = true) @CookieValue(name = ExplorationActorResolver.GUEST_COOKIE, required = false) String guestToken) {
        String locale = "en".equals(request.getAttribute(
                com.yrootlab.onmaru.web.locale.ApiLocaleFilter.ATTRIBUTE)) ? "en" : "ko";
        String cacheKey = runId + ":" + locale;
        var actor = actorResolver.resolve(sessionToken, guestToken).actor();
        var run = explorationService.getRun(actor, explorationId, runId);
        var snapshot = explorationService.get(actor, explorationId);
        var emitter = new SseEmitter(90_000L);
        var cached = cache.get(cacheKey);
        boolean ready = run.status() == ExplorationRunStatus.COMPLETED && snapshot.run() != null
                && runId.equals(snapshot.run().id()) && snapshot.board() != null;
        ArrayNode places = null;
        JsonNode board = null;
        if (ready && cached == null) {
            board = mapper.valueToTree(snapshotHydrator.hydrate(snapshot).board());
            places = placesFrom(board);
        }
        final JsonNode boardNode = board;
        final ArrayNode placeNodes = places;
        streams.execute(() -> {
            try {
                if (cached != null) {
                    replay(emitter, cached);
                } else if (!ready || placeNodes == null || placeNodes.isEmpty()) {
                    sendEvent(emitter, "done", mapper.createObjectNode().put("generated", false).put("places", 0));
                } else {
                    proxy(emitter, runId, requestBody(runId, query, boardNode, placeNodes, locale));
                }
                emitter.complete();
            } catch (Exception exception) {
                if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
                log.warn("journey curation stream ended: {}", exception.getClass().getSimpleName());
                try {
                    sendEvent(emitter, "done", mapper.createObjectNode().put("generated", false).put("places", 0));
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(exception);
                }
            }
        });
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Accel-Buffering", "no").body(emitter);
    }

    private ObjectNode requestBody(UUID runId, String query, JsonNode board, ArrayNode places, String locale) {
        ObjectNode body = mapper.createObjectNode();
        body.put("runId", runId.toString());
        body.put("locale", "en".equals(locale) ? "en" : "ko");
        body.put("query", clip(query == null || query.isBlank() ? text(board, "querySummary", "여행 추천") : query, 500));
        body.set("places", places);
        return body;
    }

    private void proxy(SseEmitter emitter, UUID runId, ObjectNode body) throws Exception {
        String revision = currentVersions.getIfAvailable() == null ? "unknown" : currentVersions.getObject().current().corpusRevision();
        var context = new CallContext(UUID.randomUUID().toString(), runId,
                UUID.randomUUID().toString().replace("-", ""), clock.instant().plusSeconds(80));
        var builder = HttpRequest.newBuilder(properties.baseUrl().resolve("/internal/v1/journey/curate/stream"))
                .timeout(Duration.ofSeconds(80))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body)));
        headers.headers(InternalAiOperationHeadersFactory.Operation.PLAN, context, revision).forEach(builder::header);
        HttpResponse<java.util.stream.Stream<String>> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofLines());
        if (response.statusCode() != 200) {
            response.body().close();
            log.warn("journey curation stream AI status={} run={}", response.statusCode(), runId);
            sendEvent(emitter, "done", mapper.createObjectNode().put("generated", false).put("places", 0));
            return;
        }
        ObjectNode assembled = mapper.createObjectNode();
        assembled.put("contentLanguage", body.path("locale").asText("ko"));
        assembled.put("intro", "");
        assembled.put("closing", "");
        ArrayNode assembledPlaces = assembled.putArray("places");
        assembled.putObject("reviews");
        JsonNode expected = body.path("places");
        String[] event = {null};
        StringBuilder data = new StringBuilder();
        try (var lines = response.body()) {
            var iterator = lines.iterator();
            while (iterator.hasNext()) {
                String line = iterator.next();
                if (line.startsWith("event:")) {
                    event[0] = line.substring(6).strip();
                } else if (line.startsWith("data:")) {
                    data.append(line.substring(5).strip());
                } else if (line.isEmpty() && event[0] != null) {
                    JsonNode payload = mapper.readTree(data.toString());
                    switch (event[0]) {
                        case "overview" -> {
                            assembled.put("intro", payload.path("intro").asText(""));
                            assembled.put("closing", payload.path("closing").asText(""));
                        }
                        case "place" -> {
                            if (!acceptPlace(expected, assembledPlaces, payload)) payload = null;
                        }
                        case "done" -> {
                            ObjectNode terminal = summary(expected, assembledPlaces, payload);
                            if (assembledPlaces.size() == expected.size()) {
                                assembled.put("generated", true);
                                for (String field : java.util.List.of("status","expectedPlaces","failedRanks","retryableRanks")) {
                                    assembled.set(field, terminal.get(field));
                                }
                                if (cache.size() >= CACHE_LIMIT) cache.clear();
                                cache.put(runId + ":" + body.path("locale").asText("ko"), assembled);
                            }
                            sendEvent(emitter, "done", terminal);
                            return;
                        }
                        case "reviews" -> assembled.set("reviews", payload);
                        default -> { }
                    }
                    if (payload != null && !payload.isNull()) sendEvent(emitter, event[0], payload);
                    event[0] = null;
                    data.setLength(0);
                }
            }
        }
        // An interrupted stream must never seal an incomplete cache entry.
        sendEvent(emitter, "done", summary(expected, assembledPlaces, mapper.createObjectNode()));
    }

    static boolean acceptPlace(JsonNode expected, ArrayNode received, JsonNode item) {
        if (!item.path("rank").isInt()) return false;
        int rank = item.path("rank").asInt();
        if (rank < 1 || rank > expected.size()
                || !expected.path(rank - 1).path("placeId").equals(item.path("placeId"))) return false;
        int index = 0;
        for (var other : received) {
            if (other.path("placeId").equals(item.path("placeId"))) return false;
            if (other.path("rank").asInt() < rank) index++;
        }
        received.insert(index, item);
        return true;
    }

    static ObjectNode summary(JsonNode expected, ArrayNode received, JsonNode upstream) {
        var meta = received.objectNode();
        var missing = meta.putArray("failedRanks");
        var retry = meta.putArray("retryableRanks");
        for (int rank = 1; rank <= expected.size(); rank++) {
            boolean found = false;
            for (var place : received) if (place.path("rank").asInt() == rank) found = true;
            if (found) continue;
            missing.add(rank);
            if (!upstream.path("retryableRanks").isArray()) retry.add(rank);
            else for (var allowed : upstream.path("retryableRanks")) {
                if (allowed.asInt() == rank) { retry.add(rank); break; }
            }
        }
        return meta.put("generated", !received.isEmpty()).put("places", received.size())
                .put("expectedPlaces", expected.size())
                .put("status", missing.isEmpty() ? "COMPLETE" : received.isEmpty() ? "FAILED" : "PARTIAL");
    }

    private void replay(SseEmitter emitter, JsonNode cached) throws Exception {
        sendEvent(emitter, "overview", mapper.createObjectNode()
                .put("intro", cached.path("intro").asText(""))
                .put("closing", cached.path("closing").asText("")));
        for (JsonNode place : cached.path("places")) sendEvent(emitter, "place", place);
        sendEvent(emitter, "reviews", cached.path("reviews"));
        sendEvent(emitter, "done", summary(cached.path("places"), (ArrayNode) cached.path("places"), cached));
    }

    private void sendEvent(SseEmitter emitter, String name, JsonNode payload) throws Exception {
        emitter.send(SseEmitter.event().name(name).data(mapper.writeValueAsString(payload), MediaType.APPLICATION_JSON));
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
