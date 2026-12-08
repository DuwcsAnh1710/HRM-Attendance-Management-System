package com.example.hrms.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Short-lived in-memory Caffeine caches for JWT resource-server validation
 * (token blacklist, employee status/passwordChangedAt, and RBAC authorities),
 * with explicit instant-invalidation hooks on security mutations.
 */
@Service
public class SecurityCacheService {

    public record EmployeeAuthState(String status, Instant passwordChangedAt) {
    }

    private final Cache<String, Boolean> invalidatedTokenCache;
    private final Cache<UUID, Optional<EmployeeAuthState>> employeeStateCache;
    private final Cache<UUID, Set<String>> employeeAuthoritiesCache;

    public SecurityCacheService(
            @Value("${app.security.cache.ttl-seconds:180}") long ttlSeconds,
            @Value("${app.security.cache.max-size:10000}") long maxSize) {
        Duration ttl = Duration.ofSeconds(Math.max(1, ttlSeconds));
        long boundedSize = Math.max(100, maxSize);
        this.invalidatedTokenCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(boundedSize)
                .build();
        this.employeeStateCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(boundedSize)
                .build();
        this.employeeAuthoritiesCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(boundedSize)
                .build();
    }

    public boolean isTokenInvalidated(String jti, Supplier<Boolean> dbLookup) {
        if (jti == null) {
            return false;
        }
        Boolean cached = invalidatedTokenCache.get(jti, k -> Boolean.TRUE.equals(dbLookup.get()));
        return Boolean.TRUE.equals(cached);
    }

    public void markTokenInvalidated(String jti) {
        if (jti != null && !jti.isBlank()) {
            afterCommit(() -> invalidatedTokenCache.put(jti, Boolean.TRUE));
        }
    }

    public Optional<EmployeeAuthState> getEmployeeAuthState(UUID employeeId,
            Supplier<EmployeeAuthState> dbLookup) {
        return employeeStateCache.get(employeeId, k -> Optional.ofNullable(dbLookup.get()));
    }

    public Set<GrantedAuthority> getEmployeeAuthorities(UUID employeeId,
            Supplier<Set<String>> dbLookup) {
        Set<String> codes = employeeAuthoritiesCache.get(employeeId, k -> {
            Set<String> loaded = dbLookup.get();
            return loaded == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(loaded));
        });
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        if (codes != null) {
            for (String code : codes) {
                authorities.add(new SimpleGrantedAuthority(code));
            }
        }
        return authorities;
    }

    public void evictEmployeeState(UUID employeeId) {
        if (employeeId != null) {
            afterCommit(() -> employeeStateCache.invalidate(employeeId));
        }
    }

    public void evictEmployeeAuthorities(UUID employeeId) {
        if (employeeId != null) {
            afterCommit(() -> employeeAuthoritiesCache.invalidate(employeeId));
        }
    }

    public void evictAllAuthorities() {
        afterCommit(employeeAuthoritiesCache::invalidateAll);
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    public void evictAll() {
        invalidatedTokenCache.invalidateAll();
        employeeStateCache.invalidateAll();
        employeeAuthoritiesCache.invalidateAll();
    }
}
