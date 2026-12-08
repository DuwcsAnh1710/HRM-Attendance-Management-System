package com.example.hrms.features.location.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AttendancePolicyRequest(
        @NotBlank @Size(max = 50) String policyCode,
        @NotBlank @Size(max = 150) String policyName,
        @NotNull Boolean requireFace,
        @NotNull Boolean requireLiveness,
        @NotNull Boolean requireGps,
        @NotNull @Positive Integer maxGpsAccuracyMeters,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 5) BigDecimal faceMatchThreshold,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo,
        @Pattern(regexp = "ACTIVE|INACTIVE") String status,
        List<@NotNull @Valid Geofence> locations) {

    public record Geofence(@NotNull UUID locationId, @NotNull @Positive Integer allowedRadiusMeters) {
    }
}
