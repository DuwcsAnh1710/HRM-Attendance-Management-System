package com.example.hrms.features.biometric.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/**
 * Never exposes embedding ciphertext or key material.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ProfileResponse {
    String profileId;
    String status;
    String encryptionKeyVersion;
    Integer embeddingDimension;
    String modelVersion;
    Instant enrolledAt;
    Instant expiresAt;
    Instant revokedAt;
}
