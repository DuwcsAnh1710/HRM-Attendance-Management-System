package com.example.hrms.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Slf4j
@Configuration
@EnableAsync
public class MailAsyncConfig {
    @Bean
    ThreadPoolTaskExecutor hrmsMailExecutor() {
        return executor("hrms-mail-", 2, 4, 256);
    }

    @Bean
    ThreadPoolTaskExecutor passwordRecoveryExecutor() {
        return executor("hrms-password-recovery-", 1, 2, 128);
    }

    private ThreadPoolTaskExecutor executor(String prefix, int core, int max, int capacity) {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix(prefix);
        executor.setCorePoolSize(core);
        executor.setMaxPoolSize(max);
        executor.setQueueCapacity(capacity);
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("Background task skipped because the {} executor is unavailable", prefix));
        return executor;
    }
}
