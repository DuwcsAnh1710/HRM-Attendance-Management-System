package com.example.hrms.features.location.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WorkLocationResponse(UUID locationId, String locationCode, String locationName, String address,
        BigDecimal latitude, BigDecimal longitude, String status, Instant createdAt) {
}
