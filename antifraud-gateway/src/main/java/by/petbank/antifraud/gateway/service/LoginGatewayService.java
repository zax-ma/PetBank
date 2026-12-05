package by.petbank.antifraud.gateway.service;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.model.BlackListMatches;
import by.petbank.antifraud.gateway.model.GatewayOutcome;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
import by.petbank.antifraud.gateway.model.telemetry.TelemetryBatchContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginGatewayService {
    private final ClientSessionService sessionService;
    private final RateLimiterService rateLimiterService;
    private final KafkaGatewayDispatcher kafkaGatewayDispatcher;
    private final Executor antifraudExecutor;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();

    @Value("${app.kafka.login-topic:antifraud-login-events}")
    private String loginTopic;

    @Value("${app.kafka.telemetry-topic:af-telemetry-events}")
    private String telemetryTopic;

    public CompletableFuture<GatewayOutcome> processLoginBinding(byte[] rawBody, String clientIp) {
        return rateLimiterService.isIdRateLimited(clientIp, "/login-binding")
                .thenComposeAsync(isRateLimited -> {
                    if (Boolean.TRUE.equals(isRateLimited)) {
                        return CompletableFuture.completedFuture(
                                GatewayOutcome.rateLimited("Too many login attempts")
                        );
                    }
                    return executeLoginBinding(rawBody, clientIp);
                }, antifraudExecutor)
                .exceptionally(ex -> {
                    log.error("Ошибка проверки RateLimit или логина для IP {}", clientIp, ex);
                    return GatewayOutcome.error("Internal error");
                });
    }

    public CompletableFuture<GatewayOutcome> processPreAuthTelemetry(byte[] rawBody, String clientIp) {
        try {
            return CompletableFuture.supplyAsync(() -> {
                TelemetryBatchContext batchEvent;
                try {
                    batchEvent = mapper.readValue(rawBody, TelemetryBatchContext.class);
                } catch (JacksonException e) {
                    log.warn("Ошибка парсинга JSON: {}", e.getMessage());
                    return CompletableFuture.completedFuture(GatewayOutcome.badRequest("Invalid payload"));
                }

                if (batchEvent == null || batchEvent.sessionId() == null || batchEvent.sessionId().isBlank()) {
                    return CompletableFuture.completedFuture(GatewayOutcome.badRequest("Missing sessionId"));
                }

                String preAuthKey = "preauth:" + batchEvent.sessionId();

                return rateLimiterService.isPreAuthRateLimited(preAuthKey, clientIp)
                        .thenApplyAsync(isLimited -> {
                            if (Boolean.TRUE.equals(isLimited)) {
                                return GatewayOutcome.rateLimited("Pre-auth telemetry limit exceeded");
                            }
                            kafkaGatewayDispatcher.sendAsync(telemetryTopic, preAuthKey, rawBody);
                            return GatewayOutcome.accepted("Accepted");
                        }, antifraudExecutor)
                        .exceptionally(ex -> {
                            log.error("Ошибка обработки pre-auth телеметрии для сессии {}", batchEvent.sessionId(), ex);
                            return GatewayOutcome.error("Internal error");
                        });
            }, antifraudExecutor).thenCompose(future -> future);

        } catch (RejectedExecutionException ex) {
            return CompletableFuture.completedFuture(
                    GatewayOutcome.unavailable("Gateway overloaded, try later")
            );
        }
    }

    private CompletableFuture<GatewayOutcome> executeLoginBinding(byte[] rawBody, String clientIp) {
        LoginBindingContext loginContext;
        try {
            loginContext = mapper.readValue(rawBody, LoginBindingContext.class);
        } catch (JacksonException e) {
            return CompletableFuture.completedFuture(GatewayOutcome.badRequest("Invalid login payload"));
        }

        if (!isValidContext(loginContext)) {
            return CompletableFuture.completedFuture(GatewayOutcome.badRequest("Missing required fields"));
        }

        String deviceId = loginContext.deviceContext().deviceId();
        List<String> suspiciousApps = loginContext.deviceContext().suspiciousAppsFlags();

        CompletableFuture<Boolean> ipCheckFuture = sessionService.isIpBlacklisted(clientIp);
        CompletableFuture<Boolean> deviceCheckFuture = sessionService.isDeviceBlacklisted(deviceId);
        CompletableFuture<List<String>> appsCheckFuture = sessionService.hasSuspiciousApps(suspiciousApps);

        return CompletableFuture.allOf(ipCheckFuture, deviceCheckFuture, appsCheckFuture)
                .thenApply(voidResult -> {
                    BlackListMatches hits = new BlackListMatches(
                            Boolean.TRUE.equals(ipCheckFuture.join()),
                            Boolean.TRUE.equals(deviceCheckFuture.join()),
                            appsCheckFuture.join()
                    );

                    if (hits.hasAnyBlackListMatch()) {
                        log.warn("Сработал черный список! RetailId: {}. Триггеры: [{}]",
                                loginContext.retailId(), hits.describeBlackListMatches(clientIp, deviceId));
                    }
                    return hits.hasAnyBlackListMatch();
                })
                .thenCompose(isBlacklisted -> sessionService.createUserSession(loginContext, clientIp, isBlacklisted))
            .thenApply(voidResult -> {
        kafkaGatewayDispatcher.sendAsync(loginTopic, loginContext.retailId(), rawBody);
        return GatewayOutcome.ok("Session initialized");
    });

    }

    private boolean isValidContext(LoginBindingContext context) {
        return context != null
                && context.retailId() != null && !context.retailId().isBlank()
                && context.sessionId() != null && !context.sessionId().isBlank()
                && context.deviceContext() != null
                && context.deviceContext().deviceId() != null && !context.deviceContext().deviceId().isBlank();
    }
}
