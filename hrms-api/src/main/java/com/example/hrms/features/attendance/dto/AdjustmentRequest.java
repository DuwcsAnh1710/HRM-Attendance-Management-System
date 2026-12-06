package com.example.hrms.features.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdjustmentRequest {
    @NotBlank
    String attendanceId;

    Instant requestedCheckIn;
    Instant requestedCheckOut;

    @NotBlank
    @Size(max = 5000)
    String reason;
}
