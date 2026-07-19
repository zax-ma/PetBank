package by.petbank.antifraud.gateway.model.login;

public record GPSLocationMetrics(
        double latitude,                  // Широта (GPS)
        double longitude,                 // Долгота (GPS)
        double locationAccuracyMeters    // Точность геолокации в метрах
) {
}
