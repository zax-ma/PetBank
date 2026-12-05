package by.petbank.antifraud.processor.service.model.login;



public record LoginBindingContext(
        String sessionId,
        String retailId,
        long loginTimestampMs,
        String ipAddress,
        int appBuildVersion,
        String fingerPrint,
        DeviceEnvironmentContext deviceContext,
        GPSLocationMetrics locationMetrics
) {}
