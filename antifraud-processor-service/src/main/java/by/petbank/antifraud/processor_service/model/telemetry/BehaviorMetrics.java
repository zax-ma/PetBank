package by.petbank.antifraud.processor_service.model;

public record BehaviorMetrics(
        boolean isCallActive,              // Активен ли GSM/VoIP звонок прямо сейчас
        int clipboardPasteCount,          // Сколько раз данные вставлялись из буфера за сессию
        double averageTouchPressure,       // Средняя сила нажатия на экран (0.0 - 1.0)
        double touchAreaAverage,           // Средняя площадь пятна контакта пальца с экраном
        double keystrokeSpeedCps,          // Скорость ввода текста (символов в секунду)
        long backspaceCount,               // Количество стираний (частые исправления = нервозность)
        long timeSpentOnCurrentScreenMs, // Время непрерывного нахождения на текущем экране
        double scrollVelocityPxPerSec,     // Скорость прокрутки экранов/списков
        int screenTouchCount
) {}
