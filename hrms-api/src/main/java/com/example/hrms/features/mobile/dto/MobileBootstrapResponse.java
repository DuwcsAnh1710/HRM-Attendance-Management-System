package com.example.hrms.features.mobile.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MobileBootstrapResponse {

    EmployeeInfo employee;
    EligibilityInfo eligibility;
    PolicyInfo policy;
    BiometricInfo biometric;
    FeatureFlags features;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class EmployeeInfo {
        String employeeId;
        String employeeCode;
        String fullName;
        String email;
        String phone;
        String cccdNumber;
        String nationality;
        String placeOfOrigin;
        String permanentAddress;
        LocalDate cccdIssueDate;
        LocalDate cccdExpiryDate;
        boolean identityVerified;
        Instant identityVerifiedAt;
        String identityVerificationMethod;
        String avatarUrl;
        String status;
        String departmentName;
        String positionName;
        List<String> roles;
        List<String> permissions;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class EligibilityInfo {
        boolean attendanceEligible;
        String reason;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class PolicyInfo {
        String policyId;
        String policyCode;
        String policyName;
        boolean requireFace;
        boolean requireLiveness;
        boolean requireGps;
        Integer maxGpsAccuracyMeters;
        BigDecimal faceMatchThreshold;
        List<LocationInfo> locations;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class LocationInfo {
        String locationId;
        String locationName;
        BigDecimal latitude;
        BigDecimal longitude;
        Integer allowedRadiusMeters;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class BiometricInfo {
        boolean consentRecorded;
        String consentStatus;
        String profileId;
        String profileStatus;
        boolean faceServiceAvailable;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class FeatureFlags {
        boolean canCheckIn;
        boolean canEnrollBiometric;
        boolean canRequestLeave;
        boolean canRequestAdjustment;
    }
}
