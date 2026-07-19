package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
import by.petbank.antifraud.gateway.model.properties.SessionProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientSessionService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private final SessionProperties properties;

    /**
     * Проверка IP-адреса по жесткому черному списку в Redis (O(1) через SET)
     */
    public boolean isIpBlacklisted(String ip) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForSet().isMember("af:blacklist:ips", ip));
        } catch (Exception e) {
            log.error("Ошибка проверки черного списка IP в Redis для: {}. Пропускаем (Fail-Open)", ip, e);
            return false; // Паттерн Fail-Open банковского уровня
        }
    }

    /**
     * Проверка DeviceId по жесткому черному списку в Redis (O(1) через SET)
     */
    public boolean isDeviceBlacklisted(String deviceId) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForSet().isMember("af:blacklist:devices", deviceId));
        } catch (Exception e) {
            log.error("Ошибка проверки черного списка устройств в Redis для: {}. Пропускаем (Fail-Open)", deviceId, e);
            return false;
        }
    }

    /**
     * Быстрый поиск retailId по sessionId для входящих батчей телеметрии
     */
    public String getRetailIdBySession(String sessionId) {
        try {
            return redisTemplate.opsForValue().get("af:session_mapping:" + sessionId);
        } catch (Exception e) {
            log.error("Ошибка поиска маппинга сессии {} в Redis", sessionId, e);
            return null;
        }
    }

    /**
     * Инициализация сессии, сохранение статики девайса/гео и создание стартового профиля риска.
     * Используется Redis Pipeline для максимальной скорости на 1000 TPS.
     */
    public void createUserSession(LoginBindingContext ctx) {
        String retailId = ctx.retailId();
        String sessionId = ctx.sessionId();

        // Формируем составные (иерархические) ключи с общим корнем retailId
        String staticDeviceKey = "retail:" + retailId + ":device_static";
        String riskProfileKey = "retail:" + retailId + ":risk_profile";
        String mappingKey = "af:session_mapping:" + sessionId;

        try {
            // Сериализуем список подозрительных приложений один раз перед пайплайном
            String suspiciousAppsJson = mapper.writeValueAsString(ctx.deviceContext().suspiciousAppsFlags());

            // Запускаем Redis Pipeline (все команды улетят в Redis в одном TCP-пакете)
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                Duration sessionTtl = properties.ttl();
                // 1. Сохраняем маппинг sessionId -> retailId для быстрого роутинга телеметрии
                byte[] rawMappingKey = mappingKey.getBytes();
                connection.stringCommands().set(rawMappingKey, retailId.getBytes());
                connection.keyCommands().expire(rawMappingKey, sessionTtl.toSeconds());

                // 2. Сохраняем статический профиль устройства (Hash)
                byte[] rawDeviceKey = staticDeviceKey.getBytes();
                connection.hashCommands().hMSet(rawDeviceKey, Map.of(
                        "deviceId".getBytes(), ctx.deviceContext().deviceId().getBytes(),
                        "fingerPrint".getBytes(), ctx.fingerPrint().getBytes(),
                        "osName".getBytes(), ctx.deviceContext().osName().getBytes(),
                        "osVersion".getBytes(), ctx.deviceContext().osVersion().getBytes(),
                        "deviceModel".getBytes(), ctx.deviceContext().deviceModel().getBytes(),
                        "appBuildVersion".getBytes(), String.valueOf(ctx.appBuildVersion()).getBytes(),
                        "suspiciousApps".getBytes(), suspiciousAppsJson.getBytes()
                ));
                connection.keyCommands().expire(rawDeviceKey, sessionTtl.toSeconds());

                // 3. Инициализируем стартовый профиль риска (RiskProfile) для этого юзера
                // Изначально все флаги чистые (false/0), Python ML обновит их в процессе
                byte[] rawRiskKey = riskProfileKey.getBytes();
                connection.hashCommands().hMSet(rawRiskKey, Map.of(
                        "sessionId".getBytes(), sessionId.getBytes(),
                        "loginTimestampMs".getBytes(), String.valueOf(ctx.loginTimestampMs()).getBytes(),
                        "initialIp".getBytes(), ctx.ipAddress().getBytes(),
                        "latitude".getBytes(), String.valueOf(ctx.locationMetrics().latitude()).getBytes(),
                        "longitude".getBytes(), String.valueOf(ctx.locationMetrics().longitude()).getBytes(),
                        "suspiciousActivityScore".getBytes(), "0.0".getBytes(), // Стартовый ML скор
                        "linkedToKnownBlackList".getBytes(), "false".getBytes()
                ));
                connection.keyCommands().expire(rawRiskKey, sessionTtl.toSeconds());

                return null; // Пайплайн возвращает список ответов, нам они тут не нужны
            });

            log.info("Успешно создана антифрод-сессия для пользователя: {}, сессия: {}", retailId, sessionId);

        } catch (Exception e) {
            log.error("Критическая ошибка инициализации сессии в Redis для юзера: {}", retailId, e);
            // Здесь можно бросить кастомное исключение, но помним, что на шлюзе
            // лучше логировать инцидент, а не ломать логин легитимному клиенту, если это сетевой сбой кэша.
        }
    }
}

