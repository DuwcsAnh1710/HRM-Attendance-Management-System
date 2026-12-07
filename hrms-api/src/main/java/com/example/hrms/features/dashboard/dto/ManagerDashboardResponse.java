package com.example.hrms.features.dashboard.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.List;

/** Manager dashboard: team attendance stats + pending approvals */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ManagerDashboardResponse {
    LocalDate from;
    LocalDate to;
    List<StatusCount> attendanceByStatus;
    Long pendingLeaveApprovals;
    Long pendingAdjustmentApprovals;
    List<LateArrival> lateArrivalsTop;
    List<HrDashboardResponse.DailyAttendancePoint> dailySeries;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class StatusCount {
        String status;
        Long count;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class LateArrival {
        String employeeCode;
        String fullName;
        Long lateDays;
    }
}
