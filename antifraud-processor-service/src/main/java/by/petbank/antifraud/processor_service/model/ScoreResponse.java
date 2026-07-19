package by.petbank.antifraud.processor_service.model;

import java.util.List;

public record TransactionScoreResponse(
        String sessionId,
        String retailId,
        float fraudProbability,        // Последний актуальный скор от ML (например, 0.92)
        String actionVerdict,          // ALLOW (пропустить), CHALLENGE (доп. верификация), BLOCK (заблокировать)
        String[] activeRiskSignals // Причины, например: ["ACTIVE_CALL_DURING_SESSION", "SUSPICIOUS_VPN"]

) {}

enum ActionVerdict {
    ALLOW, CHALLENGE, BLOCK
}
