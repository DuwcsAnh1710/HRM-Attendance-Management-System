package com.example.hrms.features.auth;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.config.SecurityCacheService;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.notification.EmailDelivery;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

@Service
public class PasswordResetService {
    private final JdbcClient jdbc;
    private final EmployeeRepository employees;
    private final PasswordEncoder passwords;
    private final RefreshTokenService refreshTokens;
    private final SecurityCacheService securityCache;
    private final ApplicationEventPublisher events;
    private final String frontendBaseUrl;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(JdbcClient jdbc, EmployeeRepository employees, PasswordEncoder passwords,
                                RefreshTokenService refreshTokens, SecurityCacheService securityCache,
                                ApplicationEventPublisher events,
                                @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.passwords = passwords;
        this.refreshTokens = refreshTokens;
        this.securityCache = securityCache;
        this.events = events;
        this.frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void issue(String email, String ip) {
        var candidate = employees.findByEmailForUpdate(email).filter(employee -> "ACTIVE".equals(employee.getStatus()));
        if (candidate.isEmpty()) return;
        var employee = candidate.get();
        UUID id = employee.getEmployeeId();
        Instant now = Instant.now();
        invalidateUnused(id, now);

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.sql("""
                INSERT INTO password_reset_tokens (employee_id, token_hash, expires_at, ip_address, created_at)
                VALUES (:owner, :hash, :expiry, :ip, :now)
                """)
                .param("owner", id).param("hash", RefreshTokenService.hash(token))
                .param("expiry", now.plus(15, ChronoUnit.MINUTES).atOffset(ZoneOffset.UTC))
                .param("ip", ip).param("now", now.atOffset(ZoneOffset.UTC)).update();
        events.publishEvent(new EmailDelivery.Message(employee.getEmail(), "Đặt lại mật khẩu HRMS",
                "Dùng liên kết sau để đặt lại mật khẩu trong vòng 15 phút:\n"
                        + frontendBaseUrl + "/reset-password?token=" + token));
    }

    @Transactional
    public void reset(String token, String newPassword) {
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AppException(ErrorCode.PASSWORD_INVALID);
        }
        String hash = RefreshTokenService.hash(token);
        UUID owner = jdbc.sql("SELECT employee_id FROM password_reset_tokens WHERE token_hash = :hash")
                .param("hash", hash).query(UUID.class).optional()
                .orElseThrow(() -> new AppException(ErrorCode.PASSWORD_RESET_INVALID));
        var employee = employees.findByIdForUpdate(owner)
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElseThrow(() -> new AppException(ErrorCode.PASSWORD_RESET_INVALID));
        var changedAt = employee.getPasswordChangedAt();
        Instant now = Instant.now();
        int consumed = jdbc.sql("""
                UPDATE password_reset_tokens SET used_at = :now
                WHERE token_hash = :hash AND employee_id = :owner AND used_at IS NULL AND expires_at > :now
                  AND (CAST(:changed AS timestamptz) IS NULL OR created_at > :changed)
                """)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("hash", hash).param("owner", owner)
                .param("changed", changedAt == null ? null : changedAt.atOffset(ZoneOffset.UTC)).update();
        if (consumed != 1) throw new AppException(ErrorCode.PASSWORD_RESET_INVALID);

        employee.setPasswordHash(passwords.encode(newPassword));
        employee.setPasswordChangedAt(Instant.now());
        invalidateUnused(owner, now);
        refreshTokens.revokeAll(owner);
        securityCache.evictEmployeeState(owner);
    }

    private void invalidateUnused(UUID owner, Instant now) {
        jdbc.sql("UPDATE password_reset_tokens SET used_at = :now WHERE employee_id = :owner AND used_at IS NULL")
                .param("now", now.atOffset(ZoneOffset.UTC)).param("owner", owner).update();
    }

    public int purgeExpiredOrUsed(Instant now) {
        return jdbc.sql("DELETE FROM password_reset_tokens WHERE expires_at <= :now OR used_at < :cutoff")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("cutoff", now.minus(7, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC)).update();
    }
}
