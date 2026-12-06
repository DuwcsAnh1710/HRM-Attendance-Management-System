package com.example.hrms.features.shift.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShiftAssignmentResponse {
    String assignmentId;
    String employeeId;
    String shiftId;
    String shiftCode;
    String shiftName;
    LocalDate effectiveFrom;
    LocalDate effectiveTo;
    UUID assignedBy;
    Set<Integer> daysOfWeek;
}
