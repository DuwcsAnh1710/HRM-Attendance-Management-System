package com.example.hrms.features.shift.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class WorkShiftResponse {
    String shiftId;
    String shiftCode;
    String shiftName;
    LocalTime startTime;
    LocalTime endTime;
    Integer breakMinutes;
    Integer lateGraceMinutes;
    Integer earlyLeaveGraceMinutes;
    Boolean isOvernight;
    String status;
}
