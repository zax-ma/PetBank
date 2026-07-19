package by.petbank.antifraud.processor_service.model;

import by.petbank.antifraud.processor_service.model.login.DeviceEnvironmentContext;
import by.petbank.antifraud.processor_service.model.telemetry.BehaviorMetrics;
import by.petbank.antifraud.processor_service.model.telemetry.NavigationTransactionContext;
import by.petbank.antifraud.processor_service.model.telemetry.NetworkGeoContext;

import java.time.Instant;

public record UserSessionContext(
        String sessionId,                                       // UUID сессии приложения
        String userId,                                          // Идентификатор клиента в банковской системе
        Instant createdAt,                                      // Время старта сессии
        Instant lastUpdatedAt,                                  // Время последнего входящего события телеметрии
        DeviceEnvironmentContext device,                               // Технический слой
        BehaviorMetrics behavior,                               // Поведенческий слой
        NetworkGeoContext networkGeo,                           // Сетевой/Гео слой
        NavigationTransactionContext navigation,               // Бизнес/Навигационный слой

        // Поля обратной связи от ML-модуля (заполняются после вызова Python сервиса)
        float currentFraudProbability,                          // Текущая вероятность фрода от 0.0 до 1.0
        String mlRecommendation
) {
    public boolean isHighRisk() {
        return "BLOCK".equalsIgnoreCase(mlRecommendation) || currentFraudProbability > 0.85;
    }
}
