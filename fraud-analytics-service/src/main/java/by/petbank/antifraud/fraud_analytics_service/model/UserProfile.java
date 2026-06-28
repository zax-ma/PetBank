package by.petbank.antifraud.fraud_analytics_service.model;

public record UserProfile(
        String retailId,
        RiskProfile riskProfile,
        UserSessionContext sessionContext,
        UserInAppTransactionContext transactionContext,

        //Данные из графа
        int communityDevicesCount,
        double communityRiskScore,
        boolean linkedToKnownBlackList


) {}
