package com.yrootlab.onmaru.web.map.viewport;

import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoBounds;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoCategory;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportInvalidRequestException;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportQuery;
import com.yrootlab.onmaru.catalog.application.query.mapinfo.MapInfoViewportQueryService;
import com.yrootlab.onmaru.web.common.error.ApiErrorResponse;
import com.yrootlab.onmaru.web.common.error.RequestIdFilter;
import com.yrootlab.onmaru.web.map.MapInfoRequestExecutor;
import com.yrootlab.onmaru.web.map.MapInfoRequestTimeoutException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.time.Duration;

@RestController
public final class MapInfoViewportController {

    private static final Logger LOGGER = LoggerFactory.getLogger(MapInfoViewportController.class);

    private final MapInfoViewportQueryService service;
    private final MeterRegistry meterRegistry;
    private final MapInfoRequestExecutor requestExecutor;

    public MapInfoViewportController(MapInfoViewportQueryService service) {
        this(service, (MeterRegistry) null, new MapInfoRequestExecutor(Duration.ofSeconds(15)));
    }

    @Autowired
    MapInfoViewportController(MapInfoViewportQueryService service, ObjectProvider<MeterRegistry> meterRegistryProvider,
                              MapInfoRequestExecutor requestExecutor) {
        this(service, meterRegistryProvider == null ? null : meterRegistryProvider.getIfAvailable(), requestExecutor);
    }

    MapInfoViewportController(MapInfoViewportQueryService service, MeterRegistry meterRegistry,
                              MapInfoRequestExecutor requestExecutor) {
        this.service = service;
        this.meterRegistry = meterRegistry;
        this.requestExecutor = requestExecutor;
    }

    @GetMapping("/api/v1/map/info/viewport")
    ResponseEntity<?> viewport(
            @RequestParam String bbox,
            @RequestParam int zoomLevel,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String snapshotId,
            @RequestParam(required = false, defaultValue = "ko-KR") String language,
            @RequestParam(required = false, defaultValue = "60") int limit,
            HttpServletRequest request) {
        long started = System.nanoTime();
        try {
            if (limit < 1) throw new MapInfoViewportInvalidRequestException("limit");
            var query = new MapInfoViewportQuery(
                    parseBbox(bbox), zoomLevel, parseCategory(category), normalize(regionCode),
                    normalize(snapshotId), language, Math.min(limit, zoomLevel <= 3 ? 120 : 60));
            var response = ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(requestExecutor.execute(() -> service.find(query)));
            record("success", category, System.nanoTime() - started);
            return response;
        } catch (MapInfoRequestTimeoutException exception) {
            record("timeout", category, 0);
            logFailure("timeout", zoomLevel, bbox, category, started, exception);
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body(new ApiErrorResponse(
                    "1.0", "CATALOG_UNAVAILABLE", "Map catalog data is temporarily unavailable.", requestId(request),
                    Map.of("timeout", true)));
        } catch (MapInfoViewportInvalidRequestException exception) {
            record("invalid", category, 0);
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(new ApiErrorResponse(
                    "1.0", "INVALID_REQUEST", "The requested map viewport is invalid.", requestId(request),
                    Map.of("field", exception.field())));
        } catch (IllegalStateException exception) {
            record("unavailable", category, 0);
            logFailure("unavailable", zoomLevel, bbox, category, started, exception);
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body(new ApiErrorResponse(
                    "1.0", "CATALOG_UNAVAILABLE", "Map catalog data is temporarily unavailable.", requestId(request),
                    Map.of()));
        }
    }

    private void logFailure(String outcome, int zoomLevel, String bbox, String category,
                            long started, Exception exception) {
        String renderMode = zoomLevel <= 3 ? "PLACE" : zoomLevel <= 7 ? "CLUSTER"
                : zoomLevel <= 10 ? "DISTRICT" : "REGION";
        LOGGER.warn("event=map_viewport outcome={} renderMode={} zoomLevel={} bbox={} category={} durationMs={} itemCount=-1",
                outcome, renderMode, zoomLevel, bbox, category,
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), exception);
    }

    private void record(String outcome, String category, long elapsedNanos) {
        if (meterRegistry == null) return;
        var tags = new String[] {"endpoint", "viewport", "outcome", outcome, "category", category == null ? "unknown" : category};
        meterRegistry.counter("onmaru.map.info.requests", tags).increment();
        if ("timeout".equals(outcome)) meterRegistry.counter("onmaru.map.info.query.timeout", "endpoint", "viewport").increment();
        if (elapsedNanos > 0) meterRegistry.timer("onmaru.map.info.query.duration", tags).record(elapsedNanos, java.util.concurrent.TimeUnit.NANOSECONDS);
    }

    private MapInfoBounds parseBbox(String value) {
        if (value == null || value.isBlank()) throw new MapInfoViewportInvalidRequestException("bbox");
        var parts = value.split(",", -1);
        if (parts.length != 4) throw new MapInfoViewportInvalidRequestException("bbox");
        try {
            return new MapInfoBounds(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                    Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
        } catch (NumberFormatException exception) {
            throw new MapInfoViewportInvalidRequestException("bbox");
        }
    }

    private MapInfoCategory parseCategory(String value) {
        try {
            var parsed = MapInfoCategory.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
            if (parsed == MapInfoCategory.ALL) throw new MapInfoViewportInvalidRequestException("category");
            return parsed;
        }
        catch (Exception exception) { throw new MapInfoViewportInvalidRequestException("category"); }
    }

    private String normalize(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private String requestId(HttpServletRequest request) {
        var attribute = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        if (attribute instanceof String id && !id.isBlank()) return id;
        var header = request.getHeader(RequestIdFilter.HEADER);
        return header == null || header.isBlank() ? UUID.randomUUID().toString() : header;
    }
}
