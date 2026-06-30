package by.petbank.antifraud.processor_service.service;

import by.petbank.antifraud.processor_service.repository.BlacklistsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class BlacklistCacheService {
    private static final String REDIS_KEY_IPS = "af:blacklist:ips";
    private final BlacklistsRepository blacklistsRepository;
    private final StringRedisTemplate redisTemplate;

    @EventListener(ApplicationReadyEvent.class)
    public void warmUpBlacklistIpRedis(){
        Set<String> blacklistIps = blacklistsRepository.getAllBlacklistedIps();
        if(!blacklistIps.isEmpty()){
            redisTemplate.delete(REDIS_KEY_IPS);
            redisTemplate.opsForSet().add(REDIS_KEY_IPS, blacklistIps.toArray(blacklistIps.toArray(new String[0])));
        }
    }

    public boolean isIpInBlacklist(String ipAddress){
        if(ipAddress == null || ipAddress.isBlank()) return false;
        return redisTemplate.opsForSet().isMember(REDIS_KEY_IPS, ipAddress);
    }
}
