package by.petbank.antifraud.processor.service.consumer;

import by.petbank.antifraud.processor.service.config.JacksonConfig;
import by.petbank.antifraud.processor.service.model.login.LoginBindingContext;
import by.petbank.antifraud.processor.service.model.telemetry.TelemetryBatchContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class SessionWorker {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private static final Duration SESSION_TTL = Duration.ofMinutes(30);

    @KafkaListener(topics = "antifraud-login-event", groupId = "antifraud-processor-group")
    public void processLoginEvent(ConsumerRecord<String, byte[]> record){
        try {
            // Ключом здесь уже является retailId (выставлен Шлюзом)
            String retailId = record.key();
            LoginBindingContext loginCtx = mapper.readValue(record.value(), LoginBindingContext.class);

            String staticDeviceKey = "retail:" + retailId + ":device_static";
            String riskProfileKey = "retail:" + retailId + ":risk_profile";
            String mappingKey = "af:session_mapping:" + loginCtx.sessionId();

            // Если шлюз почему-то не записал это в Redis (сбой сети),
            // воркер гарантированно дублирует и консистентно сохраняет статику через пайплайн
            String suspiciousAppsJson = mapper.writeValueAsString(loginCtx.deviceContext().suspiciousAppsFlags());

            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                connection.stringCommands().set(mappingKey.getBytes(), retailId.getBytes());
                connection.keyCommands().expire(mappingKey.getBytes(), SESSION_TTL.toSeconds());

                connection.hashCommands().hMSet(staticDeviceKey.getBytes(), Map.of(
                        "deviceId".getBytes(), loginCtx.deviceContext().deviceId().getBytes(),
                        "deviceModel".getBytes(), loginCtx.deviceContext().deviceModel().getBytes()
                ));
                connection.keyCommands().expire(staticDeviceKey.getBytes(), SESSION_TTL.toSeconds());
                return null;
            });

            log.debug("Воркер успешно обработал статику логина для пользователя: {}", retailId);

        } catch (Exception e) {
            log.error("Ошибка воркера при обработке события логина: {}", e.getMessage(), e);
        }
    }

    /**
     * Поток 2: Обработка ДИНАМИЧЕСКИХ батчей телеметрии (Каждые 15 секунд)
     * Внутри JSON лежит ТОЛЬКО sessionId. Ключ записи (Key) в Кафке — это retailId.
     */
    @KafkaListener(topics = "antifraud-telemetry-events", groupId = "antifraud-processor-group")
    public void processTelemetryEvent(ConsumerRecord<String, byte[]> record) {
        try {
            // КРИТИЧНО: Забираем retailId прямо из ключа Кафки!
            // Нам не нужно искать его в Редисе, Шлюз уже сделал эту работу за нас перед публикацией!
            String retailId = record.key();

            // Парсим облегченный батч телеметрии через Blackbird
            TelemetryBatchContext telemetryCtx = mapper.readValue(record.value(), TelemetryBatchContext.class);

            String riskProfileKey = "retail:" + retailId + ":risk_profile";
            String txMetricsKey = "retail:" + retailId + ":tx_metrics";

            // Атомарно обновляем динамические метрики в Redis за один сетевой прыжок
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                byte[] rawRiskKey = riskProfileKey.getBytes();

                // Обновляем время последнего входящего события телеметрии (lastUpdatedAtMs)
                connection.hashCommands().hSet(rawRiskKey,
                        "lastUpdatedAtMs".getBytes(),
                        String.valueOf(telemetryCtx.batchTimestampMs()).getBytes());

                // Пишем текущие динамические флаги безопасности (AnyDesk, VPN), чтобы транзакционный контур их видел
                connection.hashCommands().hSet(rawRiskKey,
                        "isRemoteDesktopDetected".getBytes(),
                        String.valueOf(telemetryCtx.securityStatus().isRemoteDesktopDetected()).getBytes());

                connection.hashCommands().hSet(rawRiskKey,
                        "isVpnOrProxyActive".getBytes(),
                        String.valueOf(telemetryCtx.securityStatus().isVpnOrProxyActive()).getBytes());

                // Накатываем поведенческие счетчики (анти-брутфорс/анти-кликер):
                // Считаем общее количество кликов за сессию прямо в Redis
                byte[] rawMetricsKey = txMetricsKey.getBytes();
                connection.hashCommands().hIncrBy(rawMetricsKey,
                        "total_clicks_count".getBytes(),
                        telemetryCtx.behavior().size()); // прибавляем размер батча биометрии

                // Продлеваем TTL профилей
                connection.keyCommands().expire(rawRiskKey, SESSION_TTL.toSeconds());
                connection.keyCommands().expire(rawMetricsKey, SESSION_TTL.toSeconds());

                return null;
            });

            // Данные в Redis обновлены. Теперь Python ML-сервис, который слушает этот же топик
            // "antifraud-telemetry-events" параллельно в своей Consumer Group,
            // вычитает этот же батч и запишет в "risk_profile" поле "suspiciousActivityScore".
            log.trace("Воркер успешно обработал батч телеметрии для пользователя: {}", retailId);

        } catch (Exception e) {
            log.error("Ошибка воркера при обработке батча телеметрии: {}", e.getMessage(), e);
            // Здесь битые сообщения НЕ кидаем в DLQ, так как Шлюз уже отфильтровал синтаксический мусор.
            // Сюда могут упасть только системные ошибки рантайма.
        }
    }

}
