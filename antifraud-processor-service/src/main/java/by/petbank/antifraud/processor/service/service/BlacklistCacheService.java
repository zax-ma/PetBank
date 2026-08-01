package by.petbank.antifraud.processor.service.service;

import by.petbank.antifraud.processor.service.repository.BlacklistsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Set;

import static by.petbank.antifraud.processor.service.utils.Constants.RedisKey.*;

/**
 * Класс для проверки IP, FP, App в блэклисте,
 * выгрузки блэклистов из БД postgresql в redis
 */
@Service
@RequiredArgsConstructor
public class BlacklistCacheService {

    private final BlacklistsRepository blacklistsRepository;
    private final StringRedisTemplate redisTemplate;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedRate = 1800000)
    public void warmUpCaches(){
        Set<String> blacklistIps = blacklistsRepository.getAllBlacklistedIps();
        Set<String> blacklistApps = blacklistsRepository.getAllBlacklistedApps();
        Set<String> blacklistFps = blacklistsRepository.getAllBlacklistedFps();
        if(!blacklistIps.isEmpty()){
            redisTemplate.delete(REDIS_KEY_IPS);
            redisTemplate.opsForSet().add(REDIS_KEY_IPS,
                    blacklistIps.toArray(blacklistIps.toArray(new String[0])));
        }

        if(!blacklistApps.isEmpty()){
            redisTemplate.delete(REDIS_KEY_APPS);
            redisTemplate.opsForSet().add(REDIS_KEY_APPS,
                    blacklistApps.toArray(blacklistApps.toArray(new String[0])));
        }

        if(!blacklistFps.isEmpty()){
            redisTemplate.delete(REDIS_KEY_FPS);
            redisTemplate.opsForSet().add(REDIS_KEY_FPS,
                    blacklistFps.toArray(blacklistFps.toArray(new String[0])));
        }

    }

    /**
     *Проверка, находится ли IP в Blacklist
     *
     * @param ipAddress - IP-адрес устройства
     * @return true или false
     */
    public boolean isIpInBlacklist(String ipAddress){
        if(ipAddress == null || ipAddress.isBlank()) return false;
        return redisTemplate.opsForSet().isMember(REDIS_KEY_IPS, ipAddress);
    }

    /**
     * Проверка, установлены ли на устройстве приложения из Blacklist
     *
     * @param appName - наименование приложения
     * @return true или false
     */
    public boolean isAppInBlacklist(String appName){
        if(appName == null || appName.isBlank()) return false;
        return redisTemplate.opsForSet().isMember(REDIS_KEY_APPS, appName);
    }

    /**
     * Проверка, находится ли Fingerprint в Blacklist
     *
     * @param fingerPrint - fingerprint
     * @return true или false
     */
    public boolean isFpInBlacklist(String fingerPrint){
        if(fingerPrint == null || fingerPrint.isBlank()) return false;
        return redisTemplate.opsForSet().isMember(REDIS_KEY_FPS, fingerPrint);
    }
}
