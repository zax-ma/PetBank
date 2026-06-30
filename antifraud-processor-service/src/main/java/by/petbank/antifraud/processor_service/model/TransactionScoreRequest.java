package by.petbank.antifraud.processor_service.model;

import java.time.Instant;

public record TransactionScoreRequest(
        String sessionId,            // К какой сессии привязана транзакция
        String transactionId,        // ID самой финансовой операции
        long amountCents,            // Сумма перевода (критично для оценки риска)
        String destinationAccountHash, // Куда переводят (хеш карты/телефона)
        Instant requestTimestamp
) {
}
