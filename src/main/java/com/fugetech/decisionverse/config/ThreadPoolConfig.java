package com.fugetech.decisionverse.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Slf4j
@Configuration
public class ThreadPoolConfig {

    @Bean(name = "cpuBoundThreadPool")
    public ThreadPoolTaskExecutor cpuBoundThreadPool() {
        int cpus = Runtime.getRuntime().availableProcessors();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(cpus + 1);
        executor.setMaxPoolSize(cpus + 1);
        executor.setQueueCapacity(100);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("CpuBound-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        log.info("CPU bound thread pool init; core={}, max={}", executor.getCorePoolSize(), executor.getMaxPoolSize());
        return executor;
    }

    @Primary
    @Bean(name = "ioBoundThreadPool")
    public ThreadPoolTaskExecutor ioBoundThreadPool() {
        int cpus = Runtime.getRuntime().availableProcessors();
        int corePoolSize = Math.max(4, (int) Math.ceil(cpus / 0.1) / 2);
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(corePoolSize * 2);
        executor.setQueueCapacity(1000);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("IoBound-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        log.info("IO bound thread pool init; core={}, max={}", executor.getCorePoolSize(), executor.getMaxPoolSize());
        return executor;
    }
}
