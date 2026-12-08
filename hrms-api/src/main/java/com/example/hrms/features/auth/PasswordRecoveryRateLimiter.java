package com.example.hrms.features.auth;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Component
class PasswordRecoveryRateLimiter {
    private final Cache<String, AtomicInteger> attempts = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(15))
            .maximumSize(50_000)
            .build();

    void forgot(String ip, String normalizedEmail) {
        check("forgot-ip:" + ip, 30);
        check("forgot-email:" + normalizedEmail, 5);
    }

    void reset(String ip) {
        check("reset-ip:" + ip, 30);
    }

    private void check(String key, int limit) {
        if (attempts.get(key, ignored -> new AtomicInteger()).incrementAndGet() > limit) {
            throw new AppException(ErrorCode.PASSWORD_RECOVERY_RATE_LIMITED);
        }
    }
}
