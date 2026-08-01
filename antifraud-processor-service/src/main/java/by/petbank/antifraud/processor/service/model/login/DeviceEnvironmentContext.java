package by.petbank.antifraud.processor.service.model.login;

import java.util.List;
/*
отправляется однократно вместе с логином
 */
public record DeviceEnvironmentContext(
    String deviceId,                  // Уникальный устойчивый ID устройства (Hardware ID / App Instance ID)
    String osName,                    // iOS или Android
    String osVersion,                 // Версия операционной системы (например, "15.4.1" или "14")
    String deviceModel,               // Коммерческое имя модели (например, "Apple iPhone 15 Pro")
    List<String> suspiciousAppsFlags)
{}
