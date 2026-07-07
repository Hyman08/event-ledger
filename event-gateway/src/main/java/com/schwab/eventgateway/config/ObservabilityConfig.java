package com.schwab.eventgateway.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ObservabilityConfig {

    @Bean
    public Timer requestTimer(MeterRegistry meterRegistry) {
        return Timer.builder("event.gateway.request.duration")
                .description("Duration of event gateway requests")
                .register(meterRegistry);
    }
}
