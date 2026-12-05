package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.model.GatewayOutcome;
import by.petbank.antifraud.gateway.service.LoginGatewayService;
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

import java.util.concurrent.CompletableFuture;

@Slf4j
@RestController
@RequestMapping("/api/v1/login")
@RequiredArgsConstructor
public class LoginGatewayController {

    private static final long REQUEST_TIMEOUT_MS = 2000L;
    private final LoginGatewayService loginGatewayService;

    @PostMapping("/login-binding")
    public DeferredResult<ResponseEntity<String>> bindLoginContext(
            HttpServletRequest request,
            @RequestBody byte[] rawBody) {

        String clientIp = NetworkUtils.getRealIp(request);
        return toDeferredResult(loginGatewayService.processLoginBinding(rawBody, clientIp));
    }

    @PostMapping("/preauth-telemetry")
    public DeferredResult<ResponseEntity<String>> handlePreAuthTelemetry(
            HttpServletRequest request,
            @RequestBody byte[] rawBody) {

        String clientIp = NetworkUtils.getRealIp(request);
        return toDeferredResult(loginGatewayService.processPreAuthTelemetry(rawBody, clientIp));
    }

    private DeferredResult<ResponseEntity<String>> toDeferredResult(
            CompletableFuture<GatewayOutcome> future) {

        DeferredResult<ResponseEntity<String>> deferredResult = new DeferredResult<>(REQUEST_TIMEOUT_MS);

        deferredResult.onTimeout(() ->
                deferredResult.setErrorResult(
                        ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Timeout")
                )
        );

        future.whenComplete((outcome, throwable) -> {
            if (throwable != null) {
                deferredResult.setErrorResult(
                        ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal error")
                );
            } else {
                deferredResult.setResult(mapToResponse(outcome));
            }
        });

        return deferredResult;
    }

    private ResponseEntity<String> mapToResponse(GatewayOutcome outcome) {
        HttpStatus status = switch (outcome.status()) {
            case OK -> HttpStatus.OK;
            case ACCEPTED -> HttpStatus.ACCEPTED;
            case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(outcome.message());
    }
}



