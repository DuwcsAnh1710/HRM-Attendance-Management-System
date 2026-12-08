package com.example.hrms.features.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

public interface InvalidatedTokenRepository extends JpaRepository<InvalidatedToken, String> {
    @Modifying
    @Query(value = "INSERT INTO invalidated_tokens (id, expiry_time) VALUES (:id, :expiry) ON CONFLICT (id) DO NOTHING",
            nativeQuery = true)
    void markInvalidated(String id, Instant expiry);

    @Modifying
    @Query("delete from InvalidatedToken t where t.expiryTime < :now")
    int deleteExpiredBefore(Instant now);
}
