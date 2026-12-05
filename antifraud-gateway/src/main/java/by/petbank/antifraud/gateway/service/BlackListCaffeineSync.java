package by.petbank.antifraud.gateway.service;

import com.github.benmanes.caffeine.cache.Cache;
import io.lettuce.core.api.StatefulRedisConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * Синхронизация по расписанию каждый час
 */

@Slf4j
@Service
@RequiredArgsConstructor
public class BlackListCaffeineSync {

    private final StatefulRedisConnection<String, String> redisConnection;
    private final Cache<String, Boolean> localBlackListRegistry;

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationCacheStart(){
        log.info("Инициализация шлюза: Запуск стартового прогрева блеклистов в Caffeine");
        syncBlacklists();
    }

    @Scheduled(fixedRate = 3600000)
    private void syncBlacklists() {
        try{
            var syncCommands = redisConnection.sync();
            Set<String> ips = syncCommands.smembers("af:blacklist:ips");
            Set<String> devs = syncCommands.smembers("af:blacklist:devices");

            if(ips != null){
                ips.forEach(ip -> localBlackListRegistry.put("ip:" + ip, true));
            }
            if(devs != null){
                devs.forEach(dev -> localBlackListRegistry.put("dev:" + dev, true));
            }
            log.info("Синхронизация блеклистов завершена успешно. Загружено IP: {}, Девайсов: {}",
                    ips != null ? ips.size() : 0, devs != null ? devs.size() : 0);

        } catch (Exception e) {
            log.error("Критическая ошибка фоновой синхронизации блеклистов из Redis", e);

        }
    }
}
