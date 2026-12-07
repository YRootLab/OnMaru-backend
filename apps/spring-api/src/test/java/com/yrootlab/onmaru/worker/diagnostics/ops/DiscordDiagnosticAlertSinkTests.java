package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertPolicy;
import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertSink;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DiscordDiagnosticAlertSinkTests {
    @Test
    void acceptsOnlyDiscordHttpsWebhookUrls() {
        assertThatThrownBy(() -> sink("http://discord.com/api/webhooks/1/token", mock(HttpClient.class)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> sink("https://example.com/api/webhooks/1/token", mock(HttpClient.class)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendsSanitizedAlertToDiscordAndAcceptsSuccess() throws Exception {
        var client = mock(HttpClient.class);
        var response = mock(HttpResponse.class);
        var captured = new HttpRequest[1];
        when(response.statusCode()).thenReturn(204);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenAnswer(invocation -> {
            captured[0] = invocation.getArgument(0);
            return response;
        });
        var sink = sink("https://discord.com/api/webhooks/1/token", client);
        var alert = new DiagnosticAlertSink.Alert(UUID.randomUUID(), Instant.parse("2026-12-07T00:00:00Z"),
                DiagnosticAlertPolicy.Rule.PROVIDER_ERROR_RATE,
                Map.of("providerFailures", 4, "privateQuery", "do not send", "funnel", Map.of("retrieved", 3L)),
                UUID.randomUUID(), 1);

        sink.deliver(alert);

        verify(client).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        assertThat(captured[0].uri()).isEqualTo(URI.create("https://discord.com/api/webhooks/1/token"));
        assertThat(captured[0].headers().firstValue("Content-Type")).contains("application/json");
        assertThat(captured[0].headers().firstValue("User-Agent")).contains("OnMaru-diagnostic-alert/1");
    }

    private static DiscordDiagnosticAlertSink sink(String url, HttpClient client) {
        return new DiscordDiagnosticAlertSink(url, new ObjectMapper().findAndRegisterModules(), client, Duration.ofSeconds(5));
    }
}
