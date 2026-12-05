package by.petbank.antifraud.gateway.config;

import io.lettuce.core.*;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.DefaultClientResources;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class RedisConfiguration {
    @Value("${spring.data.redis.host:localhost}")
    private String host;

    @Value("${spring.data.redis.port:6379}")
    private int port;

    @Value("${spring.data.redis.password:}")
    private String password;

    @Value("${spring.data.redis.timeout:100ms}")
    private Duration commandTimeout;

    @Bean(destroyMethod = "shutdown")
    public ClientResources lettuceClientResources() {

        int ioThreads = Math.max(4, Runtime.getRuntime().availableProcessors());
        return DefaultClientResources.builder()
                .ioThreadPoolSize(ioThreads)
                .computationThreadPoolSize(ioThreads)
                .build();
    }

    @Bean(destroyMethod = "shutdown")
    public RedisClient redisClient(ClientResources clientResources) {
        RedisURI.Builder uriBuilder = RedisURI.builder()
                .withHost(host)
                .withPort(port)
                .withTimeout(commandTimeout);

        if (password != null && !password.isBlank()) {
            uriBuilder.withPassword(password.toCharArray());
        }

        ClientOptions clientOptions = ClientOptions.builder()
                .autoReconnect(true)
                // Ограничиваем очередь запросов при обрыве связи с Redis (защита от OOM при 1000 TPS)
                .requestQueueSize(2000)
                // Если связь с Redis потеряна, сразу отклоняем новые команды (Fail-Fast -> переход в Caffeine)
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .socketOptions(SocketOptions.builder()
                        .connectTimeout(Duration.ofMillis(500))
                        .keepAlive(true)
                        .tcpNoDelay(true) // Отключаем алгоритм Нейгла для минимального Latency
                        .build())
                .timeoutOptions(TimeoutOptions.enabled(commandTimeout))
                .build();

        RedisClient client = RedisClient.create(clientResources, uriBuilder.build());
        client.setOptions(clientOptions);
        return client;
    }

    @Bean(destroyMethod = "close")
    public StatefulRedisConnection<String, String> statefulRedisConnection(RedisClient redisClient) {
        int maxAttempts = 5;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return redisClient.connect(StringCodec.UTF8);
            } catch (Exception e) {
                if (attempt == maxAttempts) {
                    throw e;
                }
                try {
                    Thread.sleep(1000L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ie);
                }
            }
        }
        throw new IllegalStateException("Не удалось подключиться к Redis");
    }

}
