package by.petbank.antifraud.processor_service.model.login;

public record GPSLocationMetrics(
        double latitude,                  // Широта (GPS)
        double longitude,                 // Долгота (GPS)
        double locationAccuracyMeters    // Точность геолокации в метрах
) {
}
