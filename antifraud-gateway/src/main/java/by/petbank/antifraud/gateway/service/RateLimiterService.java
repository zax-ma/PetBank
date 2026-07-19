package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.model.properties.RateLimitProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimiterService {

    private final StringRedisTemplate redisTemplate;
    private final RateLimitProperties properties;
    /**
     * Проверка лимита для IP-адреса (Защита от DDoS и распределенного брутфорса)
     */
    public boolean isIpRateLimited(String ip, String endpoint) {
        String redisKey = "rl:ip:" + endpoint + ":" + ip;
        long ipLimit = properties.ipLimit();
        Duration timeWindow = properties.window();
        return isLimited(redisKey, ipLimit, timeWindow);
    }

    /**
     * Проверка лимита для конкретной сессии/пользователя (Защита от флуда со стороны сломанного SDK или скрипта)
     */
    public boolean isIdRateLimited(String routingKey, String endpoint) {
        String redisKey = "rl:session:" + endpoint + ":" + routingKey;
        long sessionLimit = properties.sessionLimit();
        Duration timeWindow = properties.window();
        return isLimited(redisKey, sessionLimit, timeWindow);
    }

    /**
     * Атомарный инкремент с установкой TTL за минимальное количество тактов.
     * Мы используем встроенный механизм Redis, чтобы избежать состояния гонки.
     */
    private boolean isLimited(String key, long maxLimit, Duration ttl) {
        try {
            // Атомарно увеличиваем счетчик в Redis
            Long currentCount = redisTemplate.opsForValue().increment(key);

            if (currentCount == null) {
                return false;
            }

            // Если это самый первый запрос в рамках текущего окна времени, устанавливаем TTL
            if (currentCount == 1) {
                redisTemplate.expire(key, ttl);
            }

            // Если счетчик превысил лимит — блокируем запрос на шлюзе
            if (currentCount > maxLimit) {
                if (currentCount == maxLimit + 1) {
                    log.warn("Rate Limit превышен для ключа: {}. Текущее значение: {}", key, currentCount);
                }
                return true;
            }

            return false;

        } catch (Exception e) {
            // Паттерн Fail-Open для антифрода на шлюзе:
            // Если Redis недоступен или тормозит, мы НЕ должны блокировать вход легитимных клиентов.
            // Мы пишем критический лог, пропускаем запрос дальше, а инцидент разберет мониторинг.
            log.error("Ошибка проверки Rate Limit в Redis для ключа {}. Пропускаем запрос (Fail-Open).", key, e);
            return false;
        }
    }
}
