package by.petbank.antifraud.processor_service.model;

import java.time.Instant;

public record TelemetryBatchContext(
        String sessionId,               // Только ID сессии, retailId подтянется на бэке из Redis
        Instant batchTimestamp,         // Время формирования батча на устройстве
        String currentScreenId,         // Экран, на котором сейчас находится пользователь
        DeviceEnvironmentContext device,       // Проверка на RAT / Эмуляторы / Экран-шеринг
        NetworkGeoContext networkGeo,   // Проверка на VPN / Смену локации
        BehaviorMetrics behavior
) {
}
