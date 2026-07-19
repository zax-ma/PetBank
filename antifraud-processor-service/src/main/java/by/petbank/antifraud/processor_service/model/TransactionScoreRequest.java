package by.petbank.antifraud.processor_service.model;

import by.petbank.antifraud.processor_service.model.telemetry.NavigationTransactionContext;

public record TransactionScoreRequest(
        String sessionId,            // К какой сессии привязана транзакция
        String transactionId,        // ID самой финансовой операции
        long amountCents,            // Сумма перевода (критично для оценки риска)
        String destinationAccountHash, // Куда переводят (хеш карты/телефона)
        long requestTimestamp,
        NavigationTransactionContext navigation
) {
}
