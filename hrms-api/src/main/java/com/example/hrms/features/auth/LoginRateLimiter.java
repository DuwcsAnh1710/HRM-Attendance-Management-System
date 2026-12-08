package com.example.hrms.features.auth;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Caffeine-backed brute-force protection for /auth/log-in.
 * Enforces a bounded attempt window per (IP, email) and per IP.
 */
@Component
public class LoginRateLimiter {

    private final boolean enabled;
    private final int maxAttempts;
    private final Cache<String, AtomicInteger> attemptCache;

    public LoginRateLimiter(
            @Value("${app.security.login-rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.login-rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${app.security.login-rate-limit.window-seconds:300}") long windowSeconds) {
        this.enabled = enabled;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.attemptCache = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(Math.max(1, windowSeconds)))
                .maximumSize(50_000)
                .build();
    }

    public void checkAndRecord(String clientIp, String username) {
        if (!enabled) {
            return;
        }
        String ip = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        String user = (username == null || username.isBlank()) ? "unknown" : username.trim().toLowerCase(Locale.ROOT);

        String accountKey = "ip_user:" + ip + ":" + user;
        int accountAttempts = attemptCache.get(accountKey, k -> new AtomicInteger(0)).incrementAndGet();
        if (accountAttempts > maxAttempts) {
            throw new AppException(ErrorCode.LOGIN_RATE_LIMITED);
        }

        String ipKey = "ip:" + ip;
        int ipAttempts = attemptCache.get(ipKey, k -> new AtomicInteger(0)).incrementAndGet();
        if (ipAttempts > maxAttempts * 3) {
            throw new AppException(ErrorCode.LOGIN_RATE_LIMITED);
        }
    }

    public void checkRefreshAndRecord(String clientIp) {
        if (enabled && attemptCache.get("refresh_ip:" + clientIp, key -> new AtomicInteger())
                .incrementAndGet() > maxAttempts * 3L) {
            throw new AppException(ErrorCode.LOGIN_RATE_LIMITED);
        }
    }
}
