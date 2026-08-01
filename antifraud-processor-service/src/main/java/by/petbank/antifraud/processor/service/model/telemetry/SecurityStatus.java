package by.petbank.antifraud.processor.service.model.telemetry;

public record SecurityStatus(
        boolean isRootOrJailbreak,         // Флаг компрометации ОС (Root / Jailbreak)
        boolean isEmulator,               // Запущено ли приложение в эмуляторе
        boolean isVpnOrProxyActive,        // Использование сетевых прокси / VPN / Tor
        boolean isRemoteDesktopDetected,   // Активны ли AnyDesk, TeamViewer, RustDesk
        boolean isScreenSharingActive,     // Включена ли трансляция или запись экрана
        boolean accessibilityServicesRisk
) {}
