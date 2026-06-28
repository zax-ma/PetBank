package by.petbank.antifraud.fraud_analytics_service.model;

public record RiskProfile(
        int suspiciousActivityScore,
        int devicesCount,
        double communityRiskScore,
        boolean linkedToKnownBlackList) {
}
