package by.petbank.antifraud.gateway.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class CacheConfig {
    @Bean
    public Cache<String, Boolean> localBlacklistRegistry() {
        return Caffeine.newBuilder()
                .maximumSize(50_000) // Храним до 50 тыс. записей в памяти на случай падения Redis
                .expireAfterWrite(Duration.ofMinutes(10)) // Обновляем кэш каждые 10 минут
                .recordStats() // Полезно для метрик Prometheus/Actuator
                .build();
    }
}
