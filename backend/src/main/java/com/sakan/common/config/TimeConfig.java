package com.sakan.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Shared {@link Clock} bean for deterministic date/time handling across modules (contracts,
 * payments overdue job, and offer expiry — coordinate with M6 so only one Clock bean exists).
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
