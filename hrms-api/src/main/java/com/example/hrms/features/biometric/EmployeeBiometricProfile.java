package com.example.hrms.features.biometric;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "employee_biometric_profiles")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeBiometricProfile {
    @Id
    @Column(name = "profile_id")
    private UUID profileId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "embedding_ciphertext", nullable = false, columnDefinition = "bytea")
    private byte[] embeddingCiphertext;

    /**
     * PURGED tombstone: ciphertext column cannot be NULL (ERD NOT NULL), so
     * purge stores a single zero byte — data is unrecoverable, row kept for audit.
     */
    public void purge() {
        this.embeddingCiphertext = new byte[] { 0 };
        this.status = "PURGED";
    }

    @Column(name = "encryption_key_version", nullable = false, length = 50)
    private String encryptionKeyVersion;

    @Column(name = "embedding_dimension", nullable = false)
    private Integer embeddingDimension;

    @Column(name = "model_version", nullable = false, length = 100)
    private String modelVersion;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "enrolled_at", nullable = false)
    private Instant enrolledAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;
}
