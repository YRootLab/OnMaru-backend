package com.yrootlab.onmaru.worker.diagnostics.ops;

import com.yrootlab.onmaru.operations.diagnostics.DiagnosticAlertSink;
import com.yrootlab.onmaru.persistence.operations.diagnostics.JdbcDiagnosticOperationsStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import javax.sql.DataSource;
import java.time.Clock;
import java.net.http.HttpClient;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(DiagnosticOpsProperties.class)
public class DiagnosticOpsConfiguration {
    @Bean @ConditionalOnBean(DataSource.class)
    JdbcDiagnosticOperationsStore diagnosticOperationsStore(DataSource source,Clock clock){return new JdbcDiagnosticOperationsStore(source,clock);}
    @Bean @ConditionalOnBean(DataSource.class) @ConditionalOnMissingBean(DiagnosticAlertSink.class)
    @ConditionalOnProperty(name="onmaru.journey.diagnostics.ops.sink-mode",havingValue="LOCAL")
    DiagnosticAlertSink localDiagnosticAlertSink(JdbcDiagnosticOperationsStore store){return store::deliverLocally;}
    @Bean @ConditionalOnBean(DataSource.class) @ConditionalOnMissingBean(DiagnosticAlertSink.class)
    @ConditionalOnProperty(name="onmaru.journey.diagnostics.ops.sink-mode",havingValue="DISCORD")
    DiagnosticAlertSink discordDiagnosticAlertSink(DiagnosticOpsProperties properties,ObjectMapper objectMapper) {
        return new DiscordDiagnosticAlertSink(properties.discordWebhookUrl(),objectMapper,
                HttpClient.newBuilder().connectTimeout(properties.discordConnectTimeout())
                        .followRedirects(HttpClient.Redirect.NEVER).build(),properties.discordRequestTimeout());
    }
    @Bean @ConditionalOnBean(DataSource.class)
    DiagnosticOpsScheduler diagnosticOpsScheduler(JdbcDiagnosticOperationsStore store,Clock clock,DiagnosticOpsProperties config,ObjectProvider<DiagnosticAlertSink> sink){return new DiagnosticOpsScheduler(store,clock,config,sink.getIfAvailable());}
}
