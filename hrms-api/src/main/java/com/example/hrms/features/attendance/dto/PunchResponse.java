package com.example.hrms.features.attendance.dto;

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
public class PunchResponse {
    String attemptId;
    String attendanceId;
    String punchType;
    LocalDate workDate;
    String gpsStatus;
    BigDecimal distanceFromLocationMeters;
    String resultStatus; // SUCCESS / FAILED / PENDING_REVIEW
    String failureReason;
    Instant eventTime;
    Instant firstCheckIn;
    Instant lastCheckOut;
    Integer lateMinutes;
    Integer earlyLeaveMinutes;
}
