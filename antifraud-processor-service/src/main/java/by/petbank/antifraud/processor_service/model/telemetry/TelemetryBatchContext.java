package by.petbank.antifraud.processor_service.model;

import by.petbank.antifraud.processor_service.model.login.DeviceEnvironmentContext;
import by.petbank.antifraud.processor_service.model.telemetry.BehaviorMetrics;
import by.petbank.antifraud.processor_service.model.telemetry.NetworkGeoContext;
import by.petbank.antifraud.processor_service.model.telemetry.SecurityStatus;

import java.time.Instant;
import java.util.List;

public record TelemetryBatchContext(
        String sessionId,               // Только ID сессии, retailId подтянется на бэке из Redis
        long batchTimestamp,         // Время формирования батча на устройстве
        String currentScreenId,         // Экран, на котором сейчас находится пользователь
        NavigationTransactionContext navigation,
        DeviceEnvironmentContext device,       // Проверка на RAT / Эмуляторы / Экран-шеринг
        NetworkGeoContext networkGeo,// Проверка на VPN / Смену локации
        SecurityStatus securityStatus,
        List<BehaviorMetrics> behavior
) {
}
