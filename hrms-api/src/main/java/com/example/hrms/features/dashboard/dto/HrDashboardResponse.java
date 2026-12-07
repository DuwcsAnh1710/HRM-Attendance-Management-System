package com.example.hrms.features.dashboard.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.List;

/** HR/Admin dashboard: headcount by department + org-wide stats */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HrDashboardResponse {
    LocalDate from;
    LocalDate to;
    List<StatusCount> attendanceByStatus;
    List<DepartmentHeadcount> headcounts;
    List<DailyAttendancePoint> dailySeries;
    List<ManagerDashboardResponse.LateArrival> lateArrivalsTop;
    Long pendingLeaveApprovals;
    Long pendingAdjustmentApprovals;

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
    public static class DepartmentHeadcount {
        String departmentName;
        Long activeEmployees;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class DailyAttendancePoint {
        LocalDate workDate;
        Long checkedInCount;
        Long lateCount;
    }
}
