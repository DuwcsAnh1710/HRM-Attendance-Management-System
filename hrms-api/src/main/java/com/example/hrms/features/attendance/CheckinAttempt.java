package com.example.hrms.features.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "checkin_attempts")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckinAttempt {
    @Id
    @Column(name = "attempt_id")
    private UUID attemptId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "attendance_id")
    private UUID attendanceId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "profile_id")
    private UUID profileId;

    @Column(name = "location_id")
    private UUID locationId;

    @Column(name = "policy_id")
    private UUID policyId;

    @Column(name = "punch_type", nullable = false, length = 20)
    private String punchType;

    @Column(name = "verification_method", nullable = false, length = 20)
    private String verificationMethod;

    @Column(name = "face_match_score", precision = 6, scale = 5)
    private BigDecimal faceMatchScore;

    @Column(name = "liveness_status", nullable = false, length = 20)
    private String livenessStatus;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "gps_accuracy_meters", precision = 8, scale = 2)
    private BigDecimal gpsAccuracyMeters;

    @Column(name = "distance_from_location_meters", precision = 10, scale = 2)
    private BigDecimal distanceFromLocationMeters;

    @Column(name = "gps_status", nullable = false, length = 20)
    private String gpsStatus;

    @Column(name = "result_status", nullable = false, length = 20)
    private String resultStatus;

    @Column(name = "failure_reason", columnDefinition = "text")
    private String failureReason;

    /** client-generated UUID for double-submit protection; V7 partial unique */
    @Column(name = "client_request_id", length = 64)
    private String clientRequestId;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;
}
