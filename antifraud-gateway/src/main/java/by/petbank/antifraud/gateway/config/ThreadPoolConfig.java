package by.petbank.antifraud.gateway.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Slf4j
@Configuration
public class ThreadPoolConfig {

    @Bean(name = "antifraudExecutor")
    public Executor antifraudExecutor() {
        int cpuCores = Runtime.getRuntime().availableProcessors();

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(8, cpuCores * 2));
        executor.setMaxPoolSize(Math.max(16, cpuCores * 4));
        executor.setQueueCapacity(1000);
        executor.setKeepAliveSeconds(30);
        executor.setThreadNamePrefix("af-worker-");
        executor.setRejectedExecutionHandler((runnable, pool) -> {
            log.warn("Очередь antifraudExecutor переполнена (Active: {}, Queue: {}). Сброс нагрузки (503).",
                    pool.getActiveCount(), pool.getQueue().size());
            throw new RejectedExecutionException("Antifraud worker pool is overloaded");
        });
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);

        executor.initialize();
        return executor;
    }
}
