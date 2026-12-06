package com.example.hrms.features.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LeaveRequestDto {
    @NotBlank
    String leaveTypeId;

    @NotNull
    LocalDate startDate;

    @NotNull
    LocalDate endDate;

    /** FULL_DAY / MORNING / AFTERNOON; default FULL_DAY */
    String startPeriod;

    String endPeriod;

    /**
     * Optional: total working days in [start,end) applied by the employee's
     * own shift schedule (full day=1.0, half day=0.5). When null the service
     * computes it from shift assignments.
     */
    java.math.BigDecimal totalDays;

    @NotBlank
    @Size(max = 5000)
    String reason;
}
