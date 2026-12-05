package by.petbank.antifraud.processor.service.model.telemetry;

public record NetworkGeoContext(
        String ipAddress,                 // Текущий IPv4/IPv6 адрес
        long lastNetworkChangeTimestampMs,     //   Время последней смены вышки/сети (маркер перемещения)
        String networkType
) {}
