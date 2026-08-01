package by.petbank.antifraud.processor.service.model.telemetry;

public record BehaviorMetrics(
        long timestampMs,
        boolean isCallActive,              // Активен ли GSM/VoIP звонок прямо сейчас
        int clipboardPasteCount,          // Сколько раз данные вставлялись из буфера за сессию
        double averageTouchPressure,       // Средняя сила нажатия на экран (0.0 - 1.0)
        double touchAreaAverage,           // Средняя площадь пятна контакта пальца с экраном
        double keystrokeSpeedCps,          // Скорость ввода текста (символов в секунду)
        long backspaceCount,               // Количество стираний (частые исправления = нервозность)
        double scrollVelocityNormalized,   // Скорость скролла, нормализованная под высоту экрана (0.0 - 1.0) в секунду
        int screenTouchCount,
        int totalSwipesCount
) {}
