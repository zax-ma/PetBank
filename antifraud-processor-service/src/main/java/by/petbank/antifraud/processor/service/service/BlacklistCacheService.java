package by.petbank.antifraud.processor.service.service;

import by.petbank.antifraud.processor.service.repository.BlacklistsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;

import static by.petbank.antifraud.processor.service.utils.Constants.RedisKey.*;

/**
 * Класс для
 * выгрузки блэклистов из БД postgresql в redis
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlacklistCacheService {

    private final BlacklistsRepository blacklistsRepository;
    private final StringRedisTemplate redisTemplate;

    private static final String REDIS_KEY_IPS = "af:blacklist:ips";
    private static final String REDIS_KEY_DEVICES = "af:blacklist:devices";
    private static final String REDIS_KEY_APPS = "af:blacklist:apps";
    private static final String REDIS_KEY_FPS = "af:blacklist:fps";
    private static final String SYNC_LOCK_KEY = "af:lock:blacklist_sync";

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedRate = 1800000)
    public void warmUpCaches() {
        // Защита от одновременного запуска на нескольких инстансах processor-service
        Boolean lockAcquired = redisTemplate.opsForValue()
                .setIfAbsent(SYNC_LOCK_KEY, "locked", Duration.ofMinutes(5));
        if (!Boolean.TRUE.equals(lockAcquired)) {
            return;
        }

        try {
            atomicReplaceSet(REDIS_KEY_IPS, blacklistsRepository.getAllBlacklistedIps());
            atomicReplaceSet(REDIS_KEY_APPS, blacklistsRepository.getAllBlacklistedApps());
            atomicReplaceSet(REDIS_KEY_FPS, blacklistsRepository.getAllBlacklistedFps());

            log.info("Выгрузка черных списков из PostgreSQL в Redis завершена успешно");
        } catch (Exception e) {
            log.error("Ошибка выгрузки черных списков из PostgreSQL в Redis", e);
        } finally {
            redisTemplate.delete(SYNC_LOCK_KEY);
        }
    }

    private void atomicReplaceSet(String targetKey, Set<String> values) {
        if (values == null || values.isEmpty()) {
            redisTemplate.delete(targetKey);
            return;
        }
        String tempKey = targetKey + ":tmp";
        redisTemplate.delete(tempKey);
        redisTemplate.opsForSet().add(tempKey, values.toArray(new String[0]));
        // Атомарная подмена без окна пустого кэша
        redisTemplate.rename(tempKey, targetKey);
    }
}
