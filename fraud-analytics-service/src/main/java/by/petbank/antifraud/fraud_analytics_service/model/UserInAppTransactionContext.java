package by.petbank.antifraud.fraud_analytics_service.model;

import java.math.BigDecimal;
import java.util.Map;

public record UserInAppTransactionContext(
        String lastReceiverId,
        String lastSenderId,
        String lastAccountReceiver,
        String lastAccountSender,
        BigDecimal transactionAmount,
        Map<String, ActivityAggregator> sumAggregator,
        // Все "плавающие" параметры (merchant, terminalId, mcc, city) кладем сюда
        Map<String, String> attributes
) { }
