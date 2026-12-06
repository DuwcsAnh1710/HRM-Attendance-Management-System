package com.example.hrms.features.biometric;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "biometric_consents")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BiometricConsent {
    @Id
    @Column(name = "consent_id")
    private UUID consentId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(nullable = false, length = 100)
    private String purpose;

    @Column(name = "policy_version", nullable = false, length = 30)
    private String policyVersion;

    @Column(name = "consent_status", nullable = false, length = 20)
    private String consentStatus;

    @Column(name = "consented_at")
    private Instant consentedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;
}
