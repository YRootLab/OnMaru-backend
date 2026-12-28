package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertSink;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Sends sanitized diagnostic alerts to a Discord webhook. Delivery is retried by the outbox scheduler. */
final class DiscordDiagnosticAlertSink implements DiagnosticAlertSink {
    private static final Set<String> DISCORD_HOSTS = Set.of("discord.com", "discordapp.com", "canary.discord.com", "ptb.discord.com");
    private final URI webhook;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    DiscordDiagnosticAlertSink(String webhookUrl, ObjectMapper objectMapper, HttpClient httpClient, Duration requestTimeout) {
        if (webhookUrl == null || webhookUrl.isBlank()) throw new IllegalArgumentException("Discord webhook URL is required");
        this.webhook = URI.create(webhookUrl);
        if (!"https".equalsIgnoreCase(webhook.getScheme()) || webhook.getHost() == null || !DISCORD_HOSTS.contains(webhook.getHost().toLowerCase())) {
            throw new IllegalArgumentException("Discord webhook must use an HTTPS Discord host");
        }
        if (webhook.getPath() == null || !webhook.getPath().startsWith("/api/webhooks/")) {
            throw new IllegalArgumentException("invalid Discord webhook path");
        }
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public void deliver(Alert alert) {
        try {
            var payload = objectMapper.writeValueAsString(Map.of("content", message(alert), "allowed_mentions", Map.of("parse", new String[0])));
            var request = HttpRequest.newBuilder(webhook)
                    .timeout(requestTimeout)
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "OnMaru-diagnostic-alert/1")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            var response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) throw new IllegalStateException("Discord webhook returned HTTP " + response.statusCode());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Discord webhook delivery interrupted", interrupted);
        } catch (Exception failure) {
            throw new IllegalStateException("Discord webhook delivery failed", failure);
        }
    }

    private String message(Alert alert) {
        var metrics = new LinkedHashMap<String, Object>();
        alert.metrics().forEach((key, value) -> {
            if (value instanceof Number || value instanceof Boolean) metrics.put(key, value);
            else if (value instanceof Map<?, ?> nested) {
                var safe = nested.entrySet().stream().filter(entry -> entry.getKey() instanceof String && entry.getValue() instanceof Number)
                        .collect(Collectors.toMap(entry -> (String) entry.getKey(), Map.Entry::getValue, (left, right) -> right, LinkedHashMap::new));
                metrics.put(key, safe);
            }
        });
        var content = "🚨 OnMaru journey diagnostic alert\n"
                + "rule=" + alert.rule().name() + "\n"
                + "window=" + alert.windowStart().atOffset(ZoneOffset.UTC) + "\n"
                + "metrics=" + metrics;
        return content.length() <= 1900 ? content : content.substring(0, 1897) + "...";
    }
}
