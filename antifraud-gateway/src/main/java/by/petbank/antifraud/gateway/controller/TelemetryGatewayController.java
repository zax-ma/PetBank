package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.model.telemetry.TelemetryBatchContext;
import by.petbank.antifraud.gateway.service.ClientSessionService;
import by.petbank.antifraud.gateway.service.KafkaGatewayDispatcher;
import by.petbank.antifraud.gateway.service.RateLimiterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Slf4j
@RestController
@RequestMapping("/api/v1/telemetry")
@RequiredArgsConstructor
public class TelemetryGatewayController {

    private final KafkaGatewayDispatcher kafkaGatewayDispatcher;
    private final ClientSessionService sessionService;
    private final RateLimiterService rateLimiterService;
    private final Executor antifraudExecutor;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();

    @Value("${app.kafka.telemetry-topic:af-telemetry-events}")
    private String telemetryTopic;

    @PostMapping("/biometrics")
    public DeferredResult<ResponseEntity<String>> handleBioMetricsRequest(@RequestBody byte[] rawBody) {
        DeferredResult<ResponseEntity<String>> deferredResult = new DeferredResult<>(2000L);

        deferredResult.onTimeout(() ->
                deferredResult.setErrorResult(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Timeout")));

        try {
            CompletableFuture.runAsync(() -> processTelemetry(rawBody, deferredResult), antifraudExecutor);
        } catch (RejectedExecutionException ex) {
            deferredResult.setErrorResult(
                    ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Gateway overloaded, try later")
            );
        }

        return deferredResult;
    }

    private void processTelemetry(byte[] rawBody, DeferredResult<ResponseEntity<String>> deferredResult) {
        TelemetryBatchContext batchEvent;
        try {
            batchEvent = mapper.readValue(rawBody, TelemetryBatchContext.class);
        } catch (JacksonException ex) {
            deferredResult.setResult(ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Некорректная структура JSON"));
            return;
        }

        if (batchEvent == null || batchEvent.sessionId() == null || batchEvent.sessionId().isBlank()) {
            deferredResult.setResult(ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Отсутствует SessionId"));
            return;
        }

        String sessionId = batchEvent.sessionId();

        sessionService.getRetailIdBySession(sessionId)
                .thenComposeAsync(retailId -> {
                    if (retailId == null || retailId.isBlank()) {
                        deferredResult.setResult(ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                .body("Сессия не связана с retailId"));
                        return CompletableFuture.completedFuture(null);
                    }

                    return rateLimiterService.isIdRateLimited(retailId, "/biometrics")
                            .thenAcceptAsync(isLimited -> {
                                if (Boolean.TRUE.equals(isLimited)) {
                                    deferredResult.setResult(ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                                            .body("Rate limit exceeded"));
                                    return;
                                }

                                kafkaGatewayDispatcher.sendAsync(telemetryTopic, retailId, rawBody);
                                deferredResult.setResult(ResponseEntity.status(HttpStatus.ACCEPTED).body("Accepted"));
                            }, antifraudExecutor);
                }, antifraudExecutor)
                .exceptionally(ex -> {
                    log.error("Ошибка асинхронного пайплайна телеметрии для сессии {}", sessionId, ex);
                    deferredResult.setResult(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error"));
                    return null;
                });
    }
}

