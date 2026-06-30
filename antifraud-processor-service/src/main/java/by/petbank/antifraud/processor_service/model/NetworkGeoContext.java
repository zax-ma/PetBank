package by.petbank.antifraud.processor_service.model;

import java.time.Instant;

public record NetworkGeoContext(
        String ipAddress,                 // Текущий IPv4/IPv6 адрес
        String asn,                       // Номер автономной системы (например, AS12345)
        String isp,                       // Название интернет-провайдера (Internet Service Provider)
        double latitude,                  // Широта (GPS)
        double longitude,                 // Долгота (GPS)
        double locationAccuracyMeters,    // Точность геолокации в метрах
        Instant locationTimestamp,        // Время последнего обновления координат на устройстве
        String networkType
) { }
