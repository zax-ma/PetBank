package by.petbank.antifraud.processor.service.model.login;

/*
* Метрики локации устройства
* Широта (GPS)
* Долгота (GPS)
* Точность геолокации в метрах
* */
public record GPSLocationMetrics(
        double latitude,
        double longitude,
        double locationAccuracyMeters
) {
}
