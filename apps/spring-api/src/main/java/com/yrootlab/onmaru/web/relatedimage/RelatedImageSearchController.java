package com.yrootlab.onmaru.web.relatedimage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Naver 검색 결과를 장소의 대표 사진 대체물로 저장하지 않고,
 * 사용자가 직접 열어보는 별도 관련 사진 탐색용으로만 제공합니다.
 */
@RestController
final class RelatedImageSearchController {

    private final ObjectMapper mapper;
    private final HttpClient client;
    private final String clientId;
    private final String clientSecret;

    RelatedImageSearchController(
            ObjectMapper mapper,
            @Value("${NAVER_CLIENT_ID:}") String clientId,
            @Value("${NAVER_CLIENT_SECRET:}") String clientSecret) {
        this.mapper = mapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @GetMapping(value = "/api/v1/related-images", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> search(@RequestParam String query) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("status", "INVALID_QUERY", "items", List.of()));
        }
        if (clientId.isBlank() || clientSecret.isBlank()) {
            return ResponseEntity.ok(Map.of(
                    "status", "UNAVAILABLE",
                    "reason", "NAVER_API_NOT_CONFIGURED",
                    "items", List.of()));
        }
        try {
            URI uri = URI.create("https://openapi.naver.com/v1/search/image.json?display=5&query="
                    + URLEncoder.encode(normalized, StandardCharsets.UTF_8));
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(7))
                    .header("X-Naver-Client-Id", clientId)
                    .header("X-Naver-Client-Secret", clientSecret)
                    .header("Accept", MediaType.APPLICATION_JSON_VALUE)
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return ResponseEntity.ok(Map.of("status", "UNAVAILABLE", "reason", "NAVER_API_ERROR", "items", List.of()));
            }
            JsonNode root = mapper.readTree(response.body());
            List<Map<String, String>> items = new ArrayList<>();
            for (JsonNode item : root.path("items")) {
                items.add(Map.of(
                        "title", stripHtml(item.path("title").asText("")),
                        "thumbnailUrl", item.path("thumbnail").asText(""),
                        "sourceUrl", item.path("link").asText(""),
                        "sourceName", "네이버 이미지 검색"));
            }
            return ResponseEntity.ok(Map.of("status", "OK", "query", normalized, "items", items));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return ResponseEntity.ok(Map.of("status", "UNAVAILABLE", "reason", "REQUEST_INTERRUPTED", "items", List.of()));
        } catch (IOException | IllegalArgumentException exception) {
            return ResponseEntity.ok(Map.of("status", "UNAVAILABLE", "reason", "NAVER_API_ERROR", "items", List.of()));
        }
    }

    private String stripHtml(String value) {
        return value.replaceAll("<[^>]*>", "").replace("&amp;", "&");
    }
}
