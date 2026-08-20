package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.exception.JsonProcessingException;
import by.petbank.antifraud.gateway.model.telemetry.TelemetryBatchContext;
import by.petbank.antifraud.gateway.service.ClientSessionService;
import by.petbank.antifraud.gateway.service.KafkaGatewayDispatcher;
import by.petbank.antifraud.gateway.service.RateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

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
    private static final String TELEMETRY_TOPIC = "antifraud-telemetry-events";

    @PostMapping("/biometrics")
    public DeferredResult<ResponseEntity<String>> handleBioMetricsRequest(HttpServletRequest request,
                                                                         @RequestBody byte[] rawBody) {

        DeferredResult<ResponseEntity<String>> deferredResult = new DeferredResult<>(2000L);
        deferredResult.onTimeout(() ->
                deferredResult.setErrorResult(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Timeout")));

        CompletableFuture.runAsync(() -> {
            try {
                TelemetryBatchContext batchEvent = mapper.readValue(rawBody, TelemetryBatchContext.class);
                sessionService.getRetailIdBySession(batchEvent.sessionId())
                        .thenAcceptAsync(retailId -> {
                            String routingKey = (retailId != null) ? retailId : "preauth:" + batchEvent.sessionId();
                            if (rateLimiterService.isIdRateLimited(routingKey, "/biometrics")) {
                                deferredResult.setResult(ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Превышено допустимое количество запросов на проверку сессии"));
                            }
                            kafkaGatewayDispatcher.sendAsync(TELEMETRY_TOPIC, routingKey, rawBody);
                            deferredResult.setResult(ResponseEntity.status(HttpStatus.ACCEPTED).body("Accepted"));
                        }, antifraudExecutor);

        } catch (JsonProcessingException e) {
                deferredResult.setResult(ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid data structure"));
            } catch (Exception e) {
                log.error("Ошибка асинхронного пайплайна телеметрии", e);
                deferredResult.setResult(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error"));
            }
        }, antifraudExecutor);
        return deferredResult;
    }
}

