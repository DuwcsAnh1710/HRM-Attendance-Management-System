package com.example.hrms.features.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateDeviceStatusRequest(
        @NotBlank(message = "INVALID_DEVICE_STATUS")
        @Pattern(regexp = "ACTIVE|LOCKED", message = "INVALID_DEVICE_STATUS") String status) {
}
