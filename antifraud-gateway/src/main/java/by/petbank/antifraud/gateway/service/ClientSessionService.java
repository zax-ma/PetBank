package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
import by.petbank.antifraud.gateway.model.properties.SessionProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.RedisAsyncCommands;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientSessionService {

    private final StatefulRedisConnection<String, String> redisConnection;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private final SessionProperties properties;
    private final Cache<String, Boolean> localBlacklistRegistry = Caffeine.newBuilder()
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .maximumSize(500_000)
            .build();

    /**
     * Проверка IP-адреса по черному списку в Redis
     */
    public CompletableFuture<Boolean> isIpBlacklisted(String ip) {
        String cacheKey = "ip:" + ip;

        return  redisConnection.async().sismember("af:blacklist:ips", ip)
                .toCompletableFuture()
                .thenApply(isMember -> {
                    if (Boolean.TRUE.equals(isMember)){
                        localBlacklistRegistry.put(cacheKey, true);
                        return true;
                    }
                    return false;
                })
                .exceptionally(ex -> {
                    Boolean isLocal = localBlacklistRegistry.getIfPresent(cacheKey);
                    log.error("Ошибка проверки черного списка IP в Redis для: {}. Проверка в Caffeine", ip, ex);
                    return isLocal != null && isLocal;
                });
    }

    /**
     * Проверка DeviceId по черному списку в Redis
     */
    public CompletableFuture<Boolean> isDeviceBlacklisted(String deviceId) {
        String cacheKey = "dev:" + deviceId;
        return  redisConnection.async().sismember("af:blacklist:devices", deviceId)
                .toCompletableFuture()
                .thenApply(isMember -> {
                    if (Boolean.TRUE.equals(isMember)){
                        localBlacklistRegistry.put(cacheKey, true);
                        return true;
                    }
                    return false;
                })
                .exceptionally(ex -> {
                    Boolean isLocal = localBlacklistRegistry.getIfPresent(cacheKey);
                    log.error("Ошибка проверки черного списка устройств в Redis для: {}. Проверка в Caffeine", deviceId, ex);
                    return isLocal != null && isLocal;
                });
    }

    public CompletableFuture<String> getRetailIdBySession(String sessionId) {
        RedisAsyncCommands<String, String> asyncCommands = redisConnection.async();

        return asyncCommands.get("af:session_mapping:" + sessionId)
                .toCompletableFuture()
                .exceptionally(e -> {
                    log.error("Ошибка поиска маппинга сессии {} в Redis", sessionId, e);
                    return null;
                });
    }

    /**
     * Инициализация сессии, сохранение статики девайса/гео и создание стартового профиля риска.
     */
    public CompletableFuture<Void> createUserSession(LoginBindingContext ctx, boolean isInBlackList) {
        String retailId = ctx.retailId();
        String sessionId = ctx.sessionId();
        String staticDeviceKey = "retail:" + retailId + ":device_static";
        String riskProfileKey = "retail:" + retailId + ":risk_profile";
        String mappingKey = "af:session_mapping:" + sessionId;
        long sessionTtlSeconds = properties.ttl().toSeconds();

        try {
            String suspiciousAppsJson = mapper.writeValueAsString(ctx.deviceContext().suspiciousAppsFlags());
            RedisAsyncCommands<String, String> asyncCommands = redisConnection.async();
            return asyncCommands.set(mappingKey, retailId)
                    .thenCompose(res -> asyncCommands.expire(mappingKey, sessionTtlSeconds))
                    .thenCompose( res -> {
                        Map<String, String> deviceMap = Map.of(
                                "deviceId", ctx.deviceContext().deviceId(),
                                "fingerPrint", ctx.fingerPrint(),
                                "osName", ctx.deviceContext().osName(),
                                "osVersion", ctx.deviceContext().osVersion(),
                                "deviceModel", ctx.deviceContext().deviceModel(),
                                "appBuildVersion", String.valueOf(ctx.appBuildVersion()),
                                "suspiciousApps", suspiciousAppsJson
                        );
                        return asyncCommands.hset(staticDeviceKey, deviceMap)
                                .thenCompose(r -> asyncCommands.expire(staticDeviceKey, sessionTtlSeconds));
                    })
                    .thenCompose( res -> {
                        Map<String, String> riskMap = Map.of(
                                "sessionId", sessionId,
                                "loginTimestampMs", String.valueOf(ctx.loginTimestampMs()),
                                "initialIp", ctx.ipAddress(),
                                "latitude", String.valueOf(ctx.locationMetrics().latitude()),
                                "longitude", String.valueOf(ctx.locationMetrics().longitude()),
                                "suspiciousActivityScore", isInBlackList ? "1.0" : "0.0",
                                "linkedToKnownBlackList", String.valueOf(isInBlackList)
                        );
                        return asyncCommands.hset(riskProfileKey, riskMap)
                                .thenCompose(r -> asyncCommands.expire(riskProfileKey, sessionTtlSeconds));
                    })
                    .thenAccept(v -> log.info("Успешно создана антифрод-сессия для пользователя: {}, сессия: {}", retailId, sessionId))
                    .exceptionally(ex -> {
                        log.error("КРИТИЧЕСКИЙ СБОЙ REDIS (FAIL-CLOSED): Не удалось инициализировать сессию для юзера: {}", retailId, ex);
                        throw new RuntimeException("Anti-fraud session initialization failed due to infrastructure error", ex);
                    }).toCompletableFuture();
        } catch (Exception e) {
            log.error("Ошибка сериализации или подготовки данных для Redis, юзер: {}", retailId, e);
            return CompletableFuture.failedFuture(e);
        }
    }
}

