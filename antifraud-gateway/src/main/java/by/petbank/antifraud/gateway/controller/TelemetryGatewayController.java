package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.service.KafkaGatewayDispatcher;
import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.exception.JsonProcessingException;
import by.petbank.antifraud.gateway.model.telemetry.TelemetryBatchContext;
import by.petbank.antifraud.gateway.service.ClientSessionService;
import by.petbank.antifraud.gateway.service.RateLimiterService;
import by.petbank.antifraud.gateway.utils.NetworkUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@RestController
@RequestMapping("/api/v1/telemetry")
@RequiredArgsConstructor
public class TelemetryGatewayController {
    private final KafkaGatewayDispatcher kafkaGatewayDispatcher;
    private final ClientSessionService sessionService;
    private final RateLimiterService rateLimiterService;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();
    private static final String TELEMETRY_TOPIC = "antifraud-telemetry-events";

    @PostMapping("/biometrics")
    public ResponseEntity<String> handleBioMetricsRequest(HttpServletRequest request,
                                                                @RequestBody byte[] rawBody) {

        String clientIp = NetworkUtils.getRealIp(request);
        if (rateLimiterService.isIpRateLimited(clientIp, "/biometrics")) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Превышено допустимое количество запросов с одного IP");
        }

        try {
            TelemetryBatchContext batchEvent = mapper.readValue(rawBody, TelemetryBatchContext.class);
            String retailId = sessionService.getRetailIdBySession(batchEvent.sessionId());
            String routingKey = (retailId != null) ? retailId : "preauth:" + batchEvent.sessionId();

            if (rateLimiterService.isIdRateLimited(routingKey, "/biometrics")) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Превышено допустимое количество запросов на проверку сессии");
            }

            kafkaGatewayDispatcher.sendAsync(TELEMETRY_TOPIC, routingKey, rawBody);
            return ResponseEntity.status(HttpStatus.ACCEPTED).body("Accepted");

        } catch (JsonProcessingException e) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Недопустимая структура данных");
        }
    }
}

