package by.petbank.antifraud.fraud_analytics_service.model;

import java.math.BigDecimal;

public record ActivityAggregator(
        String windowSize,
        long count,
        BigDecimal sum,
        long firstSeen,
        long lastSeen
) {}
