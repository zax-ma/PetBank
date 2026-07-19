package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.KafkaTelemetryDispatcher;
import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.service.ClientSessionService;
import by.petbank.antifraud.gateway.service.RateLimiterService;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@RequiredArgsConstructor
public class AntifraudGatewayController {
    private final KafkaTelemetryDispatcher kafkaTelemetryDispatcher;
    private final ClientSessionService sessionService;
    private final RateLimiterService rateLimiterService;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();

    public HttpResponse handleBioMetricsRequest(HttpRequest request, byte[] rawBody) {
        // 1. Метод извлечения контекста
        String clientIp = NetworkUtils.getRealIp(request);

        // 2. Метод авторизации
        if (!TokenUtils.isValidJwt(request.getHeader("Authorization"))) {
            return HttpResponse.status(401);
        }

        try {
            // 3. Метод синтаксической проверки (Blackbird мгновенно читает структуру)
            BioEvent bioEvent = mapper.readValue(rawBody, BioEvent.class);

            // 4. Метод защиты от брутфорса/флуда (тот самый Rate Limiter в Redis)
            if (rateLimiterService.isBruteForce(bioEvent.retailId(), "/biometrics")) {
                return HttpResponse.status(429); // Too Many Requests
            }

            // 5. Метод асинхронной маршрутизации в Kafka
            kafkaDispatcher.sendToKafka("antifraud-bio-events", bioEvent.retailId(), rawBody);

            return HttpResponse.status(202); // 202 Accepted — мобилка свободна

        } catch (JsonProcessingException e) {
            // Сюда попадает синтаксический мусор от злоумышленников
            return HttpResponse.status(400).body("Invalid data structure");
        }
    }
}
