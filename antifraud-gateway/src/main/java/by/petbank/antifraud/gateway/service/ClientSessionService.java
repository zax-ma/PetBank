package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
import by.petbank.antifraud.gateway.model.properties.SessionProperties;
import com.github.benmanes.caffeine.cache.Cache;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.RedisAsyncCommands;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientSessionService {

    private final StatefulRedisConnection<String, String> redisConnection;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private final SessionProperties properties;
    private final Cache<String, Boolean> localBlacklistRegistry;

    private static final String INIT_SESSION_AND_PROFILES_LUA = """
            redis.call('SETEX', KEYS[1], ARGV[1], ARGV[2])
            redis.call('HSET', KEYS[2], unpack(ARGV, 3, 16))
            redis.call('EXPIRE', KEYS[2], ARGV[1])
            redis.call('HSET', KEYS[3], unpack(ARGV, 17, 30))
            redis.call('EXPIRE', KEYS[3], ARGV[1])
            return 1
            """;

    private volatile String initSessionScriptSha;

    @PostConstruct
    public void loadLuaScripts() {
        try {
            this.initSessionScriptSha = redisConnection.sync().scriptLoad(INIT_SESSION_AND_PROFILES_LUA);
            log.info("Lua-скрипт инициализации сессии успешно загружен в Redis. SHA: {}", initSessionScriptSha);
        } catch (Exception e) {
            log.warn("Не удалось предзагрузить Lua-скрипт в Redis при старте, будет использован fallback на EVAL", e);
        }
    }

    public CompletableFuture<Boolean> isIpBlacklisted(String ip) {
        if (ip == null || ip.isBlank()) {
            return CompletableFuture.completedFuture(false);
        }
        String cacheKey = "ip:" + ip;

        return redisConnection.async().sismember("af:blacklist:ips", ip)
                .toCompletableFuture()
                .exceptionally(ex -> {
                    log.error("Ошибка проверки черного списка IP в Redis для: {}. Fallback в Caffeine", ip, ex);
                    return Boolean.TRUE.equals(localBlacklistRegistry.getIfPresent(cacheKey));
                });
    }

    public CompletableFuture<Boolean> isDeviceBlacklisted(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            return CompletableFuture.completedFuture(false);
        }
        String cacheKey = "dev:" + deviceId;

        return redisConnection.async().sismember("af:blacklist:devices", deviceId)
                .toCompletableFuture()
                .exceptionally(ex -> {
                    log.error("Ошибка проверки черного списка устройств в Redis для: {}. Fallback в Caffeine", deviceId, ex);
                    return Boolean.TRUE.equals(localBlacklistRegistry.getIfPresent(cacheKey));
                });
    }

    public CompletableFuture<List<String>> hasSuspiciousApps(List<String> apps) {
        if (apps == null || apps.isEmpty()) {
            return CompletableFuture.completedFuture(List.of());
        }

        String[] appArray = apps.stream()
                .filter(app -> app != null && !app.isBlank())
                .distinct()
                .toArray(String[]::new);

        if (appArray.length == 0) {
            return CompletableFuture.completedFuture(List.of());
        }

        return redisConnection.async().smismember("af:blacklist:apps", appArray)
                .toCompletableFuture()
                .thenApply(results -> {
                    if (results == null) {
                        return List.<String>of();
                    }
                    List<String> matched = new ArrayList<>();
                    for (int i = 0; i < results.size(); i++) {
                        if (Boolean.TRUE.equals(results.get(i))) {
                            matched.add(appArray[i]);
                        }
                    }
                    return matched;
                })
                .exceptionally(ex -> {
                    log.error("Ошибка проверки черного списка приложений в Redis для: {}. Fallback в Caffeine", apps, ex);
                    List<String> matched = new ArrayList<>();
                    for (String app : appArray) {
                        if (Boolean.TRUE.equals(localBlacklistRegistry.getIfPresent("app:" + app))) {
                            matched.add(app);
                        }
                    }
                    return matched;
                });
    }

    public CompletableFuture<String> getRetailIdBySession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        return redisConnection.async().get("af:session_mapping:" + sessionId)
                .toCompletableFuture()
                .exceptionally(e -> {
                    log.error("Ошибка поиска маппинга сессии {} в Redis", sessionId, e);
                    return null;
                });
    }

    public CompletableFuture<Void> createUserSession(LoginBindingContext ctx, String realClientIp, boolean isInBlackList) {
        String retailId = ctx.retailId();
        String sessionId = ctx.sessionId();
        long ttlSeconds = properties.ttl().toSeconds();

        String[] keys = new String[]{
                "af:session_mapping:" + sessionId,
                "retail:{" + retailId + "}:device_static",
                "retail:{" + retailId + "}:risk_profile"
        };

        try {
            String suspiciousAppsJson = mapper.writeValueAsString(ctx.deviceContext().suspiciousAppsFlags());
            String ttlStr = String.valueOf(ttlSeconds);

            List<String> args = new ArrayList<>(30);
            args.add(ttlStr);             // ARGV[1]
            args.add(safeStr(retailId));  // ARGV[2]

            // Статика устройства: ARGV[3..16] (14 элементов)
            addPair(args, "deviceId", ctx.deviceContext().deviceId());
            addPair(args, "fingerPrint", ctx.fingerPrint());
            addPair(args, "osName", ctx.deviceContext().osName());
            addPair(args, "osVersion", ctx.deviceContext().osVersion());
            addPair(args, "deviceModel", ctx.deviceContext().deviceModel());
            addPair(args, "appBuildVersion", ctx.appBuildVersion());
            addPair(args, "suspiciousApps", suspiciousAppsJson);

            // Профиль риска: ARGV[17..30] (14 элементов)
            addPair(args, "sessionId", sessionId);
            addPair(args, "loginTimestampMs", ctx.loginTimestampMs());
            addPair(args, "initialIp", realClientIp != null ? realClientIp : ctx.ipAddress());
            addPair(args, "latitude", ctx.locationMetrics() != null ? ctx.locationMetrics().latitude() : null);
            addPair(args, "longitude", ctx.locationMetrics() != null ? ctx.locationMetrics().longitude() : null);
            addPair(args, "suspiciousActivityScore", isInBlackList ? "1.0" : "0.0");
            addPair(args, "linkedToKnownBlackList", String.valueOf(isInBlackList));

            String[] argsArray = args.toArray(new String[0]);

            return executeInitScript(keys, argsArray)
                    .thenAccept(v -> log.debug("Создана антифрод-сессия для юзера: {}, сессия: {}", retailId, sessionId))
                    .exceptionally(ex -> {
                        log.error("КРИТИЧЕСКИЙ СБОЙ REDIS (FAIL-CLOSED): Не удалось инициализировать сессию для юзера: {}", retailId, ex);
                        throw new RuntimeException("Anti-fraud session initialization failed due to infrastructure error", ex);
                    });

        } catch (Exception e) {
            log.error("Ошибка сериализации или подготовки данных для Redis, юзер: {}", retailId, e);
            return CompletableFuture.failedFuture(e);
        }
    }

    private CompletableFuture<Long> executeInitScript(String[] keys, String[] args) {
        String sha = this.initSessionScriptSha;
        RedisAsyncCommands<String, String> async = redisConnection.async();

        if (sha == null) {
            return loadAndEval(async, keys, args);
        }

        return async.<Long>evalsha(sha, ScriptOutputType.INTEGER, keys, args)
                .toCompletableFuture()
                .handle((res, ex) -> {
                    if (ex == null) {
                        return CompletableFuture.completedFuture(res);
                    }
                    if (ex.getMessage() != null && ex.getMessage().contains("NOSCRIPT")) {
                        log.warn("Скрипт не найден в кэше Redis (NOSCRIPT), перезагружаем...");
                        return loadAndEval(async, keys, args);
                    }
                    return CompletableFuture.<Long>failedFuture(ex);
                })
                .thenCompose(f -> f);
    }

    private CompletableFuture<Long> loadAndEval(RedisAsyncCommands<String, String> async, String[] keys, String[] args) {
        return async.scriptLoad(INIT_SESSION_AND_PROFILES_LUA)
                .toCompletableFuture()
                .thenCompose(newSha -> {
                    this.initSessionScriptSha = newSha;
                    return async.<Long>evalsha(newSha, ScriptOutputType.INTEGER, keys, args).toCompletableFuture();
                });
    }

    private void addPair(List<String> args, String field, Object value) {
        args.add(field);
        args.add(safeStr(value));
    }

    private String safeStr(Object value) {
        return Objects.toString(value, "");
    }
}

