package com.example.hrms.features.dashboard;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.dashboard.dto.EmployeeDashboardResponse;
import com.example.hrms.features.dashboard.dto.HrDashboardResponse;
import com.example.hrms.features.dashboard.dto.ManagerDashboardResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/dashboards")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DashboardController {

    DashboardService dashboardService;

    private UUID me() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EmployeeDashboardResponse> myDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now();
        LocalDate f = from == null ? today.withDayOfMonth(1) : from;
        LocalDate t = to == null ? today : to;
        return ApiResponse.<EmployeeDashboardResponse>builder()
                .result(dashboardService.employeeDashboard(me(), f, t)).build();
    }

    @GetMapping("/manager")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public ApiResponse<ManagerDashboardResponse> manager(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int top) {
        return ApiResponse.<ManagerDashboardResponse>builder()
                .result(dashboardService.managerDashboard(me(), from, to, top)).build();
    }

    @GetMapping("/hr")
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public ApiResponse<HrDashboardResponse> hr(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.<HrDashboardResponse>builder()
                .result(dashboardService.hrDashboard(from, to)).build();
    }
}
