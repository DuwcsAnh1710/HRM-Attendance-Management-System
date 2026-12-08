package com.example.hrms.features.location.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AttendancePolicyResponse(UUID policyId, String policyCode, String policyName, boolean requireFace,
        boolean requireLiveness, boolean requireGps, int maxGpsAccuracyMeters, BigDecimal faceMatchThreshold,
        LocalDate effectiveFrom, LocalDate effectiveTo, String status, List<Geofence> locations) {

    public record Geofence(UUID locationId, int allowedRadiusMeters, LocalDate effectiveFrom, LocalDate effectiveTo) {
    }
}
