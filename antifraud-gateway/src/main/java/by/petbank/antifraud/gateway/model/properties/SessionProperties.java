package by.petbank.antifraud.gateway.model.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.session")
public record SessionProperties(
        Duration ttl
) {}
