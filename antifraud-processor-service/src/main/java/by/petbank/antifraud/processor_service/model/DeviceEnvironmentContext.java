package by.petbank.antifraud.processor_service.model;

import java.util.List;

public record DeviceEnvironmentContext(
    String deviceId,                  // Уникальный устойчивый ID устройства (Hardware ID / App Instance ID)
    String osName,                    // iOS или Android
    String osVersion,                 // Версия операционной системы (например, "15.4.1" или "14")
    String deviceModel,               // Коммерческое имя модели (например, "Apple iPhone 15 Pro")
    boolean isRootOrJailbreak,         // Флаг компрометации ОС (Root / Jailbreak)
    boolean isEmulator,               // Запущено ли приложение в эмуляторе
    boolean isVpnOrProxyActive,        // Использование сетевых прокси / VPN / Tor
    boolean isRemoteDesktopDetected,   // Активны ли AnyDesk, TeamViewer, RustDesk
    boolean isScreenSharingActive,     // Включена ли трансляция или запись экрана
    boolean accessibilityServicesRisk, // (Для Android) Включены ли опасные спец-возможности
    List<String> suspiciousAppsFlags)
{}
