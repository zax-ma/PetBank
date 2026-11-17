package by.petbank.antifraud.gateway.model.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.rate-limits")
public record RateLimitProperties(
        long ipLimit,
        long sessionLimit,
        Duration window
) {}
