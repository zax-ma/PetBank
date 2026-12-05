package by.petbank.antifraud.gateway.model.login;

import java.util.List;
/*
Контекст окружения устройства
отправляется однократно вместе с логином

Передает Уникальный ID устройства (Hardware ID / App Instance ID)
имя ОС (iOS или Android)
Версия операционной системы (например, "15.4.1" или "14")
Коммерческое имя модели (например, "Apple iPhone 15 Pro")
Список подозрительных приложений
 */
public record DeviceEnvironmentContext(
    String deviceId,
    String osName,
    String osVersion,
    String deviceModel,
    List<String> suspiciousAppsFlags)
{}
