package com.example.hrms.features.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance_policies")
@Getter
@Setter
@NoArgsConstructor
public class AttendancePolicy {
    @Id
    @Column(name = "policy_id")
    private UUID policyId;

    @Column(name = "policy_code", nullable = false, length = 50)
    private String policyCode;

    @Column(name = "policy_name", nullable = false, length = 150)
    private String policyName;

    @Column(name = "require_face", nullable = false)
    private Boolean requireFace;

    @Column(name = "require_liveness", nullable = false)
    private Boolean requireLiveness;

    @Column(name = "require_gps", nullable = false)
    private Boolean requireGps;

    @Column(name = "max_gps_accuracy_meters", nullable = false)
    private Integer maxGpsAccuracyMeters;

    @Column(name = "face_match_threshold", nullable = false, precision = 6, scale = 5)
    private BigDecimal faceMatchThreshold;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(nullable = false, length = 20)
    private String status;
}
