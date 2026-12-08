package com.example.hrms.features.attendance;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * In-process rate limiter backed by Caffeine with automatic TTL eviction:
 * max 1 punch per employee per N seconds.
 */
@Component
public class PunchRateLimiter {

    private static final long WINDOW_MILLIS = 30_000;

    private final Cache<UUID, Long> lastPunch = Caffeine.newBuilder()
            .expireAfterWrite(WINDOW_MILLIS, TimeUnit.MILLISECONDS)
            .maximumSize(50_000)
            .build();

    public void check(UUID employeeId) {
        long now = System.currentTimeMillis();
        Long last = lastPunch.getIfPresent(employeeId);
        if (last != null && now - last < WINDOW_MILLIS) {
            throw new AppException(ErrorCode.PUNCH_RATE_LIMITED);
        }
        lastPunch.put(employeeId, now);
    }
}
