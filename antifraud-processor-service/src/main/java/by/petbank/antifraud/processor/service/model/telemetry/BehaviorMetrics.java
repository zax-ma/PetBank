package by.petbank.antifraud.processor.service.model.telemetry;
/*
Поведенческие метрики:
время метрики
Активен ли GSM/VoIP звонок прямо сейчас
Сколько раз данные вставлялись из буфера за сессию
Средняя сила нажатия на экран (0.0 - 1.0)
Средняя площадь пятна контакта пальца с экраном
Скорость ввода текста (символов в секунду)
Количество стираний (частые исправления = нервозность)
Скорость скролла, нормализованная под высоту экрана (0.0 - 1.0) в секунду
Количество нажатий
Количество свайпов
 */
public record BehaviorMetrics(
        long timestampMs,
        boolean isCallActive,
        int clipboardPasteCount,
        double averageTouchPressure,
        double touchAreaAverage,
        double keystrokeSpeedCps,
        long backspaceCount,
        double scrollVelocityNormalized,
        int screenTouchCount,
        int totalSwipesCount
) {}
