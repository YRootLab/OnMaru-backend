package com.yrootlab.onmaru.web.home;

import com.yrootlab.onmaru.config.secrets.SecretProvider;
import com.yrootlab.onmaru.tourism.catalog.TourApiClientConfiguration;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiHttpClient;
import com.yrootlab.onmaru.tourism.catalog.client.TourApiUriBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.Clock;
import java.util.List;

@Configuration
class HomeFestivalConfiguration {
    @Bean
    @Profile("production")
    HomeFestivalQueryService tourApiHomeFestivalQueryService(
            TourApiHttpClient client,
            SecretProvider secrets,
            TourApiClientConfiguration.TourApiSyncSettings settings,
            Clock clock) {
        return new TourApiHomeFestivalQueryService(client, new TourApiUriBuilder(
                settings.baseUri(), secrets.get("tourapi.service-key").current(), settings.mobileApp()), clock);
    }

    @Bean
    @Profile("!production")
    HomeFestivalQueryService emptyHomeFestivalQueryService() {
        return List::of;
    }
}
