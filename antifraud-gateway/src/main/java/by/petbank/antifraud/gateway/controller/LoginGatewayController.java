package by.petbank.antifraud.gateway.controller;

import by.petbank.antifraud.gateway.config.JacksonConfig;
import by.petbank.antifraud.gateway.exception.JsonProcessingException;
import by.petbank.antifraud.gateway.model.login.LoginBindingContext;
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
@RequestMapping("/api/v1/login")
@RequiredArgsConstructor
public class LoginGatewayController {
    private final ClientSessionService sessionService;
    private final RateLimiterService rateLimiterService;
    private final ObjectMapper mapper = JacksonConfig.getOptimizedMapper();

    @PostMapping("/login-binding")
    public ResponseEntity<String> bindLoginContext(
            HttpServletRequest request,
            @RequestBody byte[] rawBody) {

        String clientIp = NetworkUtils.getRealIp(request);

        if (rateLimiterService.isIpRateLimited(clientIp, "/login-binding")) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Too many login attempts");
        }

        if (sessionService.isIpBlacklisted(clientIp)) {
            log.warn("Попытка входа с заблокированного IP: {}", clientIp);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied");
        }
        try {
            LoginBindingContext loginContext = mapper.readValue(rawBody, LoginBindingContext.class);
            if (sessionService.isDeviceBlacklisted(loginContext.deviceContext().deviceId())) {
                log.warn("Попытка входа с заблокированного устройства: {}", loginContext.deviceContext().deviceId());
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Device is blacklisted");
            }
            sessionService.createUserSession(loginContext);
            return ResponseEntity.ok("Session initialized");

        } catch (JsonProcessingException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Invalid login payload");
        }
    }
}
