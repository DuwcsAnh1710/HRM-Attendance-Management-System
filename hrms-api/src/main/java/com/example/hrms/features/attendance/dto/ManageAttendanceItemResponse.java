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
public class ManageAttendanceItemResponse {
    String attendanceId;
    String employeeId;
    String employeeCode;
    String employeeName;
    String departmentId;
    String departmentName;
    String shiftId;
    String shiftCode;
    String shiftName;
    LocalDate workDate;
    Instant firstCheckIn;
    Instant lastCheckOut;
    Integer totalWorkMinutes;
    Integer lateMinutes;
    Integer earlyLeaveMinutes;
    String status;
    String note;
}
