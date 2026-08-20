package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.exception.JsonProcessingException;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
import by.petbank.antifraud.gateway.service.ClientSessionService;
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
import org.springframework.web.context.request.async.DeferredResult;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Slf4j
@RestController
@RequestMapping("/api/v1/login")
@RequiredArgsConstructor
public class LoginGatewayController {
    private final ClientSessionService sessionService;
    private final Executor antifraudExecutor;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();

    @PostMapping("/login-binding")
    public DeferredResult<ResponseEntity<String>> bindLoginContext(
            HttpServletRequest request,
            @RequestBody byte[] rawBody) {

        DeferredResult<ResponseEntity<String>> deferredResult = new DeferredResult<>(2000L);
        String clientIp = NetworkUtils.getRealIp(request);

        deferredResult.onTimeout(() ->
                deferredResult.setErrorResult(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Timeout")));

        CompletableFuture.runAsync(() -> {
            try {
                LoginBindingContext loginContext = mapper.readValue(rawBody, LoginBindingContext.class);

                sessionService.isIpBlacklisted(clientIp)
                        .thenComposeAsync(isIpBanned -> {
                            if (isIpBanned) {
                                log.warn("Попытка входа с заблокированного IP: {}", clientIp);
                                deferredResult.setResult(ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied"));
                                return CompletableFuture.completedFuture(null);
                            }

                            return sessionService.isDeviceBlacklisted(loginContext.deviceContext().deviceId())
                                    .thenComposeAsync(isDeviceBanned -> {
                                        if (isDeviceBanned) {
                                            log.warn("Попытка входа с заблокированного устройства: {}", loginContext.deviceContext().deviceId());
                                            deferredResult.setResult(ResponseEntity.status(HttpStatus.FORBIDDEN).body("Device is blacklisted"));
                                            return CompletableFuture.completedFuture(null);
                                        }

                                        return sessionService.createUserSession(loginContext)
                                                .thenAccept(v -> {
                                                    deferredResult.setResult(ResponseEntity.ok("Session initialized"));
                                                });
                                    }, antifraudExecutor);
                        }, antifraudExecutor)
                        .exceptionally(ex -> {
                            log.error("Критическая ошибка внутри асинпотоковой цепочки логина", ex);
                            deferredResult.setResult(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error"));
                            return null;
                        });
            } catch (JsonProcessingException e) {
                deferredResult.setResult(ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid login payload"));
            } catch (Exception e) {
                log.error("Внутренняя ошибка при обработке логина", e);
                deferredResult.setResult(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error"));
            }
        }, antifraudExecutor);

        return deferredResult;
    }
}



