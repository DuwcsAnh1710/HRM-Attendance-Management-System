package com.example.hrms.features.attendance.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AttendanceStatusResponse {
    LocalDate workDate;
    String shiftId;
    String shiftCode;
    String shiftName;
    LocalTime shiftStart;
    LocalTime shiftEnd;
    Boolean isOvernight;
    Boolean hasAssignmentToday;
    String attendanceId; // null if no open attendance yet
    String attendanceStatus; // OPEN / COMPLETED / ...
    Instant firstCheckIn;
    Instant lastCheckOut;
    String nextAction; // CHECK_IN / CHECK_OUT / NONE
    String locationName;
    Integer allowedRadiusMeters;
}
