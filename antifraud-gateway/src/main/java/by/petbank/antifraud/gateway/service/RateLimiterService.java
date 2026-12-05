package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.model.properties.RateLimitProperties;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimiterService {

    private final StatefulRedisConnection<String, String> redisConnection;
    private final RateLimitProperties properties;

    private static final String RATE_LIMIT_LUA = """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return current
            """;

    public CompletableFuture<Boolean> isIdRateLimited(String routingKey, String endpoint) {
        String redisKey = "rl:session:" + endpoint + ":" + routingKey;
        long maxLimit = properties.sessionLimit();
        long windowSeconds = properties.window().toSeconds();

        return evaluateLimit(redisKey, maxLimit, windowSeconds);
    }

    public CompletableFuture<Boolean> isPreAuthRateLimited(String preAuthKey, String clientIp) {
        String sessionKey = "rl:preauth:sess:" + preAuthKey;
        // лимит: максимум 3 батча до логина за 5 минут (300 сек)
        CompletableFuture<Boolean> sessionLimitFuture = evaluateLimit(sessionKey, 3L, 300L);

        if (clientIp == null || clientIp.isBlank()) {
            return sessionLimitFuture;
        }

        String ipKey = "rl:preauth:ip:" + clientIp;
        // Защита от перебора/генерации фейковых sessionId с одного IP: максимум 15 запросов за 5 минут
        CompletableFuture<Boolean> ipLimitFuture = evaluateLimit(ipKey, 15L, 300L);

        return sessionLimitFuture.thenCombine(ipLimitFuture, (isSessionLimited, isIpLimited) ->
                Boolean.TRUE.equals(isSessionLimited) || Boolean.TRUE.equals(isIpLimited)
        );
    }

    private CompletableFuture<Boolean> evaluateLimit(String redisKey, long maxLimit, long windowSeconds) {
        String ttlSeconds = String.valueOf(windowSeconds);

        return redisConnection.async()
                .<Long>eval(RATE_LIMIT_LUA, ScriptOutputType.INTEGER, new String[]{redisKey}, ttlSeconds)
                .toCompletableFuture()
                .thenApply(currentCount -> {
                    if (currentCount == null) {
                        return false;
                    }
                    if (currentCount > maxLimit) {
                        if (currentCount == maxLimit + 1) {
                            log.warn("Rate Limit превышен для ключа: {}. Текущее значение: {}", redisKey, currentCount);
                        }
                        return true;
                    }
                    return false;
                })
                .exceptionally(ex -> {
                    log.error("Ошибка проверки Rate Limit в Redis для ключа {}. Пропускаем запрос (Fail-Open).", redisKey, ex);
                    return false;
                });
    }
}
