package com.example.hrms.features.biometric.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EmployeeBiometricResponse(
        UUID employeeId, String employeeCode, String employeeName, String employeeStatus,
        String consentStatus, Instant consentRecordedAt, Profile profile) {

    public record Profile(UUID profileId, String status, String modelVersion, Instant enrolledAt,
            Instant expiresAt, Instant revokedAt) {
    }

    public record Detail(EmployeeBiometricResponse employee, List<Profile> profiles) {
    }

    public record Change(UUID employeeId, int affectedProfiles) {
    }
}
