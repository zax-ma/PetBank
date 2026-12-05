package by.petbank.antifraud.processor.service.consumer;

import by.petbank.antifraud.processor.service.config.JacksonConfig;
import by.petbank.antifraud.processor.service.model.login.LoginBindingContext;
import by.petbank.antifraud.processor.service.model.telemetry.TelemetryBatchContext;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.RedisAsyncCommands;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@Component
@RequiredArgsConstructor
public class SessionWorker {

    private final StatefulRedisConnection<String, String> redisConnection;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private static final Duration SESSION_TTL = Duration.ofMinutes(30);
    private final Executor antifraudExecutor;

    /**
     * Поток 1: Обработка событий ЛОГИНА (Статика)
     * Сюда данные прилетают один раз при успешной авторизации.
     */
    @KafkaListener(topics = "antifraud-login-event", groupId = "antifraud-processor-group")
    public void processLoginEvent(ConsumerRecord<String, byte[]> record) {
        // Уходим из потока Kafka-консьюмера в пул воркеров ОС, чтобы не блокировать чтение очереди
        CompletableFuture.runAsync(() -> {
            try {
                // Ключом здесь является retailId (выставлен Шлюзом)
                String retailId = record.key();
                if (retailId == null) return;

                // Быстрый неблокирующий парсинг через Blackbird
                LoginBindingContext loginCtx = mapper.readValue(record.value(), LoginBindingContext.class);

                String staticDeviceKey = "retail:" + retailId + ":device_static";
                String riskProfileKey = "retail:" + retailId + ":risk_profile";
                String mappingKey = "af:session_mapping:" + loginCtx.sessionId();

                long sessionTtlSeconds = SESSION_TTL.toSeconds();
                String suspiciousAppsJson = mapper.writeValueAsString(loginCtx.deviceContext().suspiciousAppsFlags());

                // Включаем асинхронный неблокирующий режим Lettuce
                RedisAsyncCommands<String, String> async = redisConnection.async();

                // 1. Асинхронно дублируем маппинг сессии
                CompletableFuture<Boolean> mappingFuture = async.set(mappingKey, retailId)
                        .thenCompose(res -> async.expire(mappingKey, sessionTtlSeconds))
                        .toCompletableFuture();

                // 2. Асинхронно дублируем ПОЛНЫЙ статический профиль устройства (Hash)
                Map<String, String> deviceMap = Map.of(
                        "deviceId", loginCtx.deviceContext().deviceId(),
                        "fingerPrint", loginCtx.fingerPrint(),
                        "osName", loginCtx.deviceContext().osName(),
                        "osVersion", loginCtx.deviceContext().osVersion(),
                        "deviceModel", loginCtx.deviceContext().deviceModel(),
                        "appBuildVersion", String.valueOf(loginCtx.appBuildVersion()),
                        "suspiciousApps", suspiciousAppsJson
                );
                CompletableFuture<Boolean> deviceFuture = async.hset(staticDeviceKey, deviceMap)
                        .thenCompose(res -> async.expire(staticDeviceKey, sessionTtlSeconds))
                        .toCompletableFuture();

                // 3. Асинхронно дублируем стартовый профиль риска (RiskProfile)
                // Если шлюз пометил этот лог флагом блеклиста, мы берем его из заголовков или контекста
                Map<String, String> riskMap = Map.of(
                        "sessionId", loginCtx.sessionId(),
                        "loginTimestampMs", String.valueOf(loginCtx.loginTimestampMs()),
                        "initialIp", loginCtx.ipAddress(),
                        "latitude", String.valueOf(loginCtx.locationMetrics().latitude()),
                        "longitude", String.valueOf(loginCtx.locationMetrics().longitude()),
                        "suspiciousActivityScore", "0.0", // Базовое состояние, Python ML обновит при телеметрии
                        "linkedToKnownBlackList", "false"
                );
                CompletableFuture<Boolean> riskFuture = async.hset(riskProfileKey, riskMap)
                        .thenCompose(res -> async.expire(riskProfileKey, sessionTtlSeconds))
                        .toCompletableFuture();

                // Промышленная склейка фьюч через конвейер (без allOf)
                mappingFuture
                        .thenCompose(r -> deviceFuture)
                        .thenCompose(r -> riskFuture)
                        .thenAccept(v -> log.debug("Воркер подтвердил консистентность сессии в Redis для юзера: {}", retailId))
                        .exceptionally(ex -> {
                            log.error("Ошибка асинхронной записи статики в Redis внутри воркера для: {}", retailId, ex);
                            return null;
                        });

            } catch (Exception e) {
                log.error("Ошибка воркера при обработке события логина из Кафки", e);
            }
        }, antifraudExecutor);
    }
    /**
     * Поток 2: Обработка ДИНАМИЧЕСКИХ батчей телеметрии (Каждые 15 секунд + Force Flush формы)
     * Внутри JSON лежит ТОЛЬКО sessionId. Ключ записи (Key) в Кафке — это retailId.
     */
    @KafkaListener(topics = "antifraud-telemetry-events", groupId = "antifraud-processor-group")
    public void processTelemetryEvent(ConsumerRecord<String, byte[]> record) {
        // Уходим из потока Kafka-консьюмера в пул воркеров ОС, чтобы не блокировать чтение очереди
        CompletableFuture.runAsync(() -> {
            try {
                // КРИТИЧНО: Забираем retailId прямо из ключа Кафки!
                // Нам не нужно искать его в Редисе, Шлюз уже сделал эту работу за нас перед публикацией!
                String retailId = record.key();
                if (retailId == null) return;

                // Парсим облегченный батч телеметрии через Blackbird
                TelemetryBatchContext telemetryCtx = mapper.readValue(record.value(), TelemetryBatchContext.class);

                String riskProfileKey = "retail:" + retailId + ":risk_profile";
                String txMetricsKey = "retail:" + retailId + ":tx_metrics";
                long sessionTtlSeconds = SESSION_TTL.toSeconds();

                // Включаем асинхронный неблокирующий режим Lettuce
                RedisAsyncCommands<String, String> async = redisConnection.async();

                // 1. Асинхронно обновляем динамический профиль риска (Hash)
                Map<String, String> riskUpdate = Map.of(
                        "lastUpdatedAtMs", String.valueOf(telemetryCtx.batchTimestampMs()),
                        "isRemoteDesktopDetected", String.valueOf(telemetryCtx.securityStatus().isRemoteDesktopDetected()),
                        "isVpnOrProxyActive", String.valueOf(telemetryCtx.securityStatus().isVpnOrP c   roxyActive())
                );
                CompletableFuture<Long> riskFuture = async.hset(riskProfileKey, riskUpdate)
                        .thenCompose(res -> async.expire(riskProfileKey, sessionTtlSeconds))
                        .toCompletableFuture();

                // 2. Асинхронно накатываем поведенческие счетчики (анти-брутфорс/анти-кликер)
                // Считаем общее количество кликов за сессию прямо в Redis через hincrby
                int clicksInBatch = telemetryCtx.behavior() != null ? telemetryCtx.behavior().size() : 0;
                CompletableFuture<Long> metricsFuture = async.hincrby(txMetricsKey, "total_clicks_count", clicksInBatch)
                        .thenCompose(res -> async.expire(txMetricsKey, sessionTtlSeconds))
                        .toCompletableFuture();

                // 3. ПЛАН «Б» (Асинхронный пре-скоринг): Если в батче прилетел контекст формы (Force Flush),
                // мы параллельно отправляем его в Python ML-сервис для моментальной оценки риска.
                CompletableFuture<Void> mlFuture;
                if (telemetryCtx.form() != null) {
                    // Вызываем неблокирующий HTTP/gRPC клиент к Python ML
                    mlFuture = mlService.predictBehaviorRiskAsync(telemetryCtx, retailId)
                            .thenComposeAsync(mlResult -> {
                                // Записываем вердикт Python на опережение в Redis
                                Map<String, String> mlUpdate = Map.of(
                                        "suspiciousActivityScore", String.valueOf(mlResult.score()),
                                        "mlRecommendation", mlResult.recommendation()
                                );
                                return async.hset(riskProfileKey, mlUpdate);
                            }, antifraudExecutor)
                            .thenAccept(res -> log.debug("Вердикт пре-скоринга сохранен в Redis для юзера: {}", retailId));
                } else {
                    mlFuture = CompletableFuture.completedFuture(null);
                }

                // Промышленная плоская склейка фьюч через конвейер (без allOf)
                riskFuture
                        .thenCompose(r -> metricsFuture)
                        .thenCompose(r -> mlFuture)
                        .thenAccept(v -> {
                            if (log.isTraceEnabled()) {
                                log.trace("Телеметрия и пре-скоринг успешно обработаны для пользователя: {}", retailId);
                            }
                        })
                        .exceptionally(ex -> {
                            log.error("Ошибка асинхронного обновления метрик телеметрии для: {}", retailId, ex);
                            return null;
                        });

            } catch (Exception e) {
                log.error("Ошибка воркера при обработке батча телеметрии", e);
            }
        }, antifraudExecutor);
    }



}
