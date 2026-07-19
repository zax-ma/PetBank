package by.petbank.antifraud.processor_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static by.petbank.antifraud.processor_service.utils.Constants.RedisKey.REDIS_KEY_APPS;

@Service
@RequiredArgsConstructor
public class LoginCheckService {
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public List<String> checkUserAppsAgainstRedis(List<String> userAppPackages){
        List<String> detectedThreats = new ArrayList<>();
        if(userAppPackages == null || userAppPackages.isEmpty()){
            return detectedThreats;
        }
        List<Object> results = redisTemplate.executePipelined((RedisCallback<Object>) connection ->
        {
            for (String pkg : userAppPackages) {
             //   connection.setCommands().sIsMember(REDIS_KEY_APPS.getBytes())
            }
            //TODO
            return null;
        });
                return detectedThreats;
    }
}
