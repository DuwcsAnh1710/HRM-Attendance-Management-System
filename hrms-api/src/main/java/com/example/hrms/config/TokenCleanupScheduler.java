package com.example.hrms.config;

import com.example.hrms.features.auth.InvalidatedTokenRepository;
import com.example.hrms.features.auth.RefreshTokenService;
import com.example.hrms.features.auth.PasswordResetService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TokenCleanupScheduler {

    InvalidatedTokenRepository invalidatedTokenRepository;
    RefreshTokenService refreshTokens;
    PasswordResetService passwordResets;

    /**
     * Purge expired revoked tokens daily at 03:00 Asia/Ho_Chi_Minh so the blacklist stays bounded.
     */
    @Scheduled(cron = "${app.security.token-cleanup-cron:0 0 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public int purgeExpiredTokens() {
        Instant now = Instant.now();
        int removed = invalidatedTokenRepository.deleteExpiredBefore(now);
        if (removed > 0) {
            log.info("Purged {} expired invalidated tokens", removed);
        }
        return removed + refreshTokens.deleteExpiredOrOldRevocations(now) + passwordResets.purgeExpiredOrUsed(now);
    }
}
