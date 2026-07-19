package by.petbank.antifraud.gateway.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ClientContextService {
    private static final String SESSION_PREFIX = "retail:%s:session";
    private static final String METRICS_PREFIX = "retail:%s:tx_metrics";
    private final StringRedisTemplate redisTemplate;

    public void saveClientSession(String retailId, String sessionId){
        String redisKey = String.format(SESSION_PREFIX, retailId);
        Map<String, String> sessionFields = Map.of(
                "sessionId", sessionId,
                "bioScore", "0.0"
        );

        redisTemplate.opsForHash().putAll(redisKey, sessionFields);
        redisTemplate.expire(redisKey, Duration.ofMinutes(60));
    }
}
