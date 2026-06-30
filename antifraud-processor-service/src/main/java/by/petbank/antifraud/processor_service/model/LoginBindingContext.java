package by.petbank.antifraud.processor_service.model;

import java.time.Instant;

public record LoginBindingContext(
        String sessionId,          // Создается мобильным приложением при старте
        String retailId,           // Возвращается бэкендом банка после успешного логина
        Instant loginTimestamp,    // Время входа
        String deviceId,           // Железобетонный ID устройства (Device Fingerprint)
        String ipAddress,          // Сетевой IP для базовой гео-проверки
        boolean isNewDeviceForUser,
        double communityRiskScore,
        boolean linkedToKnownBlackList,
        String location
) {
}
