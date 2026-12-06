package com.example.hrms.config;

import com.example.hrms.features.auth.InvalidatedTokenRepository;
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

    /**
     * Purge expired revoked tokens once per hour so the blacklist stays bounded.
     */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 600_000)
    @Transactional
    public void purgeExpiredTokens() {
        int removed = invalidatedTokenRepository.deleteExpiredBefore(Instant.now());
        if (removed > 0) {
            log.info("Purged {} expired invalidated tokens", removed);
        }
    }
}
