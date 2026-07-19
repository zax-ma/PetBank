package by.petbank.antifraud.processor_service.model.login;

import java.time.Instant;

public record LoginBindingContext(
        String sessionId,          // Создается мобильным приложением при старте
        String retailId,           // Возвращается бэкендом банка после успешного логина
        long loginTimestampMs,    // Время входа
        String ipAddress,          // Сетевой IP для базовой гео-проверки
        int appBuildVersion,
        String fingerPrint,
        DeviceEnvironmentContext deviceContext,
        GPSLocationMetrics locationMetrics
) {}
