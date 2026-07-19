package by.petbank.antifraud.processor_service.model.server;

public record RiskProfile(
        int suspiciousActivityScore,
        int devicesCount,
        double communityRiskScore,
        boolean linkedToKnownBlackList,
        boolean suspiciousLocation,
        boolean suspiciousIp,
        boolean isNewDeviceForUser
) {}
