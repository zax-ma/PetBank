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
     * Проверка лимита для конкретной сессии/пользователя
     */
    public boolean isIdRateLimited(String routingKey, String endpoint) {
        String redisKey = "rl:session:" + endpoint + ":" + routingKey;
        long sessionLimit = properties.sessionLimit();
        Duration timeWindow = properties.window();
        return isLimited(redisKey, sessionLimit, timeWindow);
    }

    /**
     * Атомарный инкремент с установкой TTL .
     */
    private boolean isLimited(String key, long maxLimit, Duration ttl) {
        try {
            Long currentCount = redisTemplate.opsForValue().increment(key);
            if (currentCount == null) {
                return false;
            }
            if (currentCount == 1) {
                redisTemplate.expire(key, ttl);
            }
            if (currentCount > maxLimit) {
                if (currentCount == maxLimit + 1) {
                    log.warn("Rate Limit превышен для ключа: {}. Текущее значение: {}", key, currentCount);
                }
                return true;
            }
            return false;

        } catch (Exception e) {
            log.error("Ошибка проверки Rate Limit в Redis для ключа {}. Пропускаем запрос (Fail-Open).", key, e);
            return false;
        }
    }
}
