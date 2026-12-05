package by.petbank.antifraud.gateway.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.module.blackbird.BlackbirdModule;

@Configuration
public class JacksonConfig {
    private static final ObjectMapper OPTIMIZED_MAPPER = JsonMapper.builder()
            .addModule(new BlackbirdModule())
            .build();


    @Bean
    public JsonMapperBuilderCustomizer blackbirdCustomizer() {
        return builder -> builder.addModule(new BlackbirdModule());
    }

    public static ObjectMapper getOptimizedMapper(){
        return OPTIMIZED_MAPPER;
    }
}
