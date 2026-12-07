package com.example.hrms.features.attendance.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdjustmentResponse {
    String adjustmentId;
    String attendanceId;
    String employeeId;
    String employeeCode;
    String employeeName;
    LocalDate workDate;
    Instant requestedCheckIn;
    Instant requestedCheckOut;
    String reason;
    String status;
    Instant createdAt;
    Instant updatedAt;
}
