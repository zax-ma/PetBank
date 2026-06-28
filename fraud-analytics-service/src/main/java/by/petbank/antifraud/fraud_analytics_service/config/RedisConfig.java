package by.petbank.antifraud.fraud_analytics_service.config;

import by.petbank.antifraud.fraud_analytics_service.model.UserProfile;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.nio.file.attribute.UserPrincipal;

@Configuration
public class RedisConfig {
    @Bean
    public RedisTemplate<String, UserProfile> redisTemplate(RedisConnectionFactory factory){
        RedisTemplate<String, UserProfile> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new JacksonJsonRedisSerializer<Object>(UserPrincipal.class));
        return template;
    }
}
