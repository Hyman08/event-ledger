package com.schwab.accountservice.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ObservabilityConfig {

    @Bean
    public Timer requestTimer(MeterRegistry meterRegistry) {
        return Timer.builder("account.service.request.duration")
                .description("Duration of account service requests")
                .register(meterRegistry);
    }
}
