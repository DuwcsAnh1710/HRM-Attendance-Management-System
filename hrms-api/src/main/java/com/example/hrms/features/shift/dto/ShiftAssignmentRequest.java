package com.example.hrms.features.shift.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.Set;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShiftAssignmentRequest {
    @NotBlank
    String employeeId;

    @NotBlank
    String shiftId;

    @NotNull
    LocalDate effectiveFrom;

    LocalDate effectiveTo; // nullable = open-ended

    @NotEmpty
    Set<Integer> daysOfWeek; // ISO 1=Mon..7=Sun
}
