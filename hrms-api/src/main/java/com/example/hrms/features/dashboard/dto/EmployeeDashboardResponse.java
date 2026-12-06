package com.example.hrms.features.dashboard.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.List;

/**
 * Employee dashboard: own attendance summary + today's shift + leave balance
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeDashboardResponse {
    LocalDate today;
    Integer totalWorkDays;
    Integer lateCount;
    Integer absentCount;
    Long totalWorkMinutes;
    Integer pendingLeaveRequests;
    List<BalanceEntry> leaveBalances;
    List<TodayShift> todayShifts;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class BalanceEntry {
        String typeCode;
        String typeName;
        java.math.BigDecimal allocatedDays;
        java.math.BigDecimal remainingDays;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class TodayShift {
        String shiftCode;
        String shiftName;
        java.time.LocalTime startTime;
        java.time.LocalTime endTime;
        Boolean isOvernight;
    }
}
