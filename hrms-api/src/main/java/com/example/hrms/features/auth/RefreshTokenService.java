package com.example.hrms.features.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private final JdbcClient jdbc;
    private final long expirationMillis;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(JdbcClient jdbc, @Value("${app.jwt.refresh-expiration}") long expirationMillis) {
        if (expirationMillis <= 0) throw new IllegalArgumentException("Refresh token expiration must be positive");
        this.jdbc = jdbc;
        this.expirationMillis = expirationMillis;
    }

    public record Issued(String token, Instant expiresAt) {
        @Override
        public String toString() {
            return "Issued refresh token (expiresAt=" + expiresAt + ")";
        }
    }

    record Stored(Instant expiresAt, boolean revoked) {}

    Optional<UUID> owner(String hash) {
        return jdbc.sql("SELECT employee_id FROM refresh_tokens WHERE token_hash = :hash")
                .param("hash", hash).query(UUID.class).optional();
    }

    Optional<Stored> find(String hash) {
        return jdbc.sql("SELECT expires_at, revoked_at FROM refresh_tokens WHERE token_hash = :hash FOR UPDATE")
                .param("hash", hash)
                .query((rs, row) -> new Stored(rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("revoked_at") != null))
                .optional();
    }

    // Callers serialize mutations for the same employee using employees FOR UPDATE.
    Issued issue(UUID employeeId, String userAgent, String ipAddress, Instant now) {
        byte[] bytes = new byte[64];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = now.plusMillis(expirationMillis);
        jdbc.sql("""
                INSERT INTO refresh_tokens (employee_id, token_hash, expires_at, user_agent, ip_address)
                VALUES (:employee, :hash, :expiry, :userAgent, :ip)
                """)
                .param("employee", employeeId).param("hash", hash(raw))
                .param("expiry", expiresAt.atOffset(ZoneOffset.UTC))
                .param("userAgent", limit(userAgent, 512)).param("ip", limit(ipAddress, 64))
                .update();
        return new Issued(raw, expiresAt);
    }

    void replace(String oldHash, String replacement, Instant now) {
        jdbc.sql("""
                UPDATE refresh_tokens SET revoked_at = :now, replaced_by_hash = :replacement
                WHERE token_hash = :hash
                """)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("replacement", hash(replacement))
                .param("hash", oldHash).update();
    }

    void revoke(UUID employeeId, String raw) {
        jdbc.sql("""
                UPDATE refresh_tokens SET revoked_at = NOW()
                WHERE employee_id = :employee AND token_hash = :hash AND revoked_at IS NULL
                """)
                .param("employee", employeeId).param("hash", hash(raw)).update();
    }

    public void revokeAll(UUID employeeId) {
        jdbc.sql("""
                UPDATE refresh_tokens SET revoked_at = NOW()
                WHERE employee_id = :employee AND revoked_at IS NULL AND expires_at > NOW()
                """).param("employee", employeeId).update();
    }

    public int deleteExpiredOrOldRevocations(Instant now) {
        return jdbc.sql("DELETE FROM refresh_tokens WHERE expires_at <= :now OR revoked_at < :cutoff")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("cutoff", now.minus(30, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .update();
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String limit(String value, int length) {
        return value == null ? null : value.substring(0, Math.min(value.length(), length));
    }
}
