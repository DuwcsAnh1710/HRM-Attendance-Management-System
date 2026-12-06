package com.example.hrms.features.attendance;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-process rate limiter: max 1 punch per employee per N seconds.
 * Sufficient for a single API node; replace with Redis-based limiter when
 * running multiple instances.
 */
@Component
public class PunchRateLimiter {

    private static final long WINDOW_MILLIS = 30_000;

    private final Map<UUID, Long> lastPunch = new ConcurrentHashMap<>();

    public void check(UUID employeeId) {
        long now = System.currentTimeMillis();
        Long last = lastPunch.get(employeeId);
        if (last != null && now - last < WINDOW_MILLIS) {
            throw new AppException(ErrorCode.PUNCH_RATE_LIMITED);
        }
        lastPunch.put(employeeId, now);
    }
}
