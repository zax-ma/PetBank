package by.petbank.antifraud.processor_service.model.telemetry;

import by.petbank.antifraud.processor_service.model.login.DeviceEnvironmentContext;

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
