package com.example.hrms.features.leave.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LeaveRequestResponse {
    String requestId;
    String employeeId;
    String leaveTypeId;
    String typeCode;
    String typeName;
    LocalDate startDate;
    LocalDate endDate;
    String startPeriod;
    String endPeriod;
    BigDecimal totalDays;
    String reason;
    String status;
    Instant createdAt;
    Instant updatedAt;
}
