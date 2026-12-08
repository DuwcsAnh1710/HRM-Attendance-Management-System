package com.example.hrms.features.device.dto;

import java.time.Instant;
import java.util.UUID;

public record DeviceResponse(UUID deviceId, UUID employeeId, String employeeCode, String employeeName,
        String deviceName, String deviceType, String browserName, String operatingSystem, String status,
        Instant registeredAt, Instant lastUsedAt) {
}
