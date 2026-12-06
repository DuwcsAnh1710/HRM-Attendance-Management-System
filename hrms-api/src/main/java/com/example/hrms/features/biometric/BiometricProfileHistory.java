package com.example.hrms.features.biometric;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "biometric_profile_history")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BiometricProfileHistory {
    @Id
    @Column(name = "history_id")
    private UUID historyId;

    @Column(name = "profile_id", nullable = false)
    private UUID profileId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(name = "performed_by")
    private UUID performedBy;

    @Column(columnDefinition = "text")
    private String reason;

    @Column(name = "performed_at", nullable = false)
    private Instant performedAt;
}
