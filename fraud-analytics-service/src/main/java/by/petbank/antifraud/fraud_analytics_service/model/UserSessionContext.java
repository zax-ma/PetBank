package by.petbank.antifraud.fraud_analytics_service.model;

import java.util.Map;

public record UserSessionContext(
        String currentlyDeviceId,
        String currentIp,
        String currentCountryCode,
        long lastActionTimestamp,
        Map<String, ActivityAggregator> countAggregator
) {}
