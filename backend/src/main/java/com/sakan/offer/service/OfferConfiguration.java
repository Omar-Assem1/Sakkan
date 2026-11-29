package com.sakan.offer.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OfferConfiguration {

    @Bean
    Duration offerDefaultExpiration(
            @Value("${app.offer.default-expiration:P7D}") Duration defaultExpiration) {
        return defaultExpiration;
    }
}
