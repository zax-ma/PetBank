package by.petbank.antifraud.gateway.model.telemetry;

import java.util.List;

public record TelemetryBatchContext(
        String sessionId,               // Только ID сессии, retailId подтянется на бэке из Redis
        long batchTimestampMs,         // Время формирования батча на устройстве
        NavigationTransactionContext navigation,
        NetworkGeoContext networkGeo,// Проверка на VPN / Смену локации
        SecurityStatus securityStatus,
        List<BehaviorMetrics> behavior
) {
}
