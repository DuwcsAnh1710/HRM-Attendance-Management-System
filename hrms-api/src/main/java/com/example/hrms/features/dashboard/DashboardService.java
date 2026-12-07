package com.example.hrms.features.dashboard;

import com.example.hrms.features.dashboard.dto.EmployeeDashboardResponse;
import com.example.hrms.features.dashboard.dto.HrDashboardResponse;
import com.example.hrms.features.dashboard.dto.ManagerDashboardResponse;
import com.example.hrms.features.leave.LeaveRequestRepository;
import com.example.hrms.features.leave.LeaveService;
import com.example.hrms.features.shift.ShiftService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

import com.example.hrms.features.attendance.AttendanceService;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DashboardService {

        DashboardRepository dashboardRepository;
        LeaveRequestRepository leaveRequestRepository;
        ShiftService shiftService;
        LeaveService leaveService;
        EmployeeRepository employeeRepository;
        EmployeeRoleRepository employeeRoleRepository;
        RoleRepository roleRepository;

        public EmployeeDashboardResponse employeeDashboard(UUID employeeId, LocalDate from, LocalDate to) {
                var stats = dashboardRepository.employeeAttendanceStats(employeeId, from, to);
                long total = stats.isEmpty() ? 0 : (long) stats.get(0)[0];
                long late = stats.isEmpty() ? 0 : (long) stats.get(0)[1];
                long absent = stats.isEmpty() ? 0 : (long) stats.get(0)[2];
                long workMinutes = stats.isEmpty() ? 0 : (long) stats.get(0)[3];

                List<EmployeeDashboardResponse.TodayShift> todayShifts = shiftService
                                .getSchedule(employeeId.toString(), LocalDate.now(), LocalDate.now())
                                .stream()
                                .map(e -> EmployeeDashboardResponse.TodayShift.builder()
                                                .shiftCode(e.getShiftCode())
                                                .shiftName(e.getShiftName())
                                                .startTime(e.getStartTime())
                                                .endTime(e.getEndTime())
                                                .isOvernight(e.getIsOvernight())
                                                .build())
                                .toList();

                long pendingLeave = leaveRequestRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId).stream()
                                .filter(r -> "PENDING".equals(r.getStatus())).count();

                return EmployeeDashboardResponse.builder()
                                .today(LocalDate.now(AttendanceService.BUSINESS_ZONE))
                                .totalWorkDays((int) total)
                                .lateCount((int) late)
                                .absentCount((int) absent)
                                .totalWorkMinutes(workMinutes)
                                .pendingLeaveRequests((int) pendingLeave)
                                .leaveBalances(leaveService.myBalances(employeeId, LocalDate.now().getYear())
                                                .getEntries().stream()
                                                .map(e -> EmployeeDashboardResponse.BalanceEntry.builder()
                                                                .typeCode(e.getTypeCode())
                                                                .typeName(e.getTypeName())
                                                                .allocatedDays(e.getAllocatedDays())
                                                                .remainingDays(e.getRemainingDays())
                                                                .build())
                                                .toList())
                                .todayShifts(todayShifts)
                                .build();
        }

        public ManagerDashboardResponse managerDashboard(LocalDate from, LocalDate to, int topN) {
                return managerDashboard(null, from, to, topN);
        }

        public ManagerDashboardResponse managerDashboard(UUID actorId, LocalDate from, LocalDate to, int topN) {
                UUID departmentId = resolveScopedDepartment(actorId);
                List<ManagerDashboardResponse.StatusCount> statusCounts = dashboardRepository
                                .attendanceStatusCounts(from, to, departmentId).stream()
                                .map(r -> ManagerDashboardResponse.StatusCount.builder()
                                                .status((String) r[0]).count((Long) r[1]).build())
                                .toList();
                List<ManagerDashboardResponse.LateArrival> lateTop = dashboardRepository
                                .lateArrivalsTop(from, to, topN, departmentId).stream()
                                .map(r -> ManagerDashboardResponse.LateArrival.builder()
                                                .employeeCode((String) r[0]).fullName((String) r[1])
                                                .lateDays((Long) r[2]).build())
                                .toList();
                List<HrDashboardResponse.DailyAttendancePoint> dailySeries = dashboardRepository
                                .dailyAttendanceSeries(from, to, departmentId).stream()
                                .map(r -> HrDashboardResponse.DailyAttendancePoint.builder()
                                                .workDate((LocalDate) r[0])
                                                .checkedInCount((Long) r[1])
                                                .lateCount((Long) r[2])
                                                .build())
                                .toList();
                return ManagerDashboardResponse.builder()
                                .from(from).to(to)
                                .attendanceByStatus(statusCounts)
                                .pendingLeaveApprovals(dashboardRepository.pendingLeaveCount(departmentId))
                                .pendingAdjustmentApprovals(dashboardRepository.pendingAdjustmentCount(departmentId))
                                .lateArrivalsTop(lateTop)
                                .dailySeries(dailySeries)
                                .build();
        }

        public HrDashboardResponse hrDashboard(LocalDate from, LocalDate to) {
                List<HrDashboardResponse.StatusCount> statusCounts = dashboardRepository
                                .attendanceStatusCounts(from, to).stream()
                                .map(r -> HrDashboardResponse.StatusCount.builder()
                                                .status((String) r[0]).count((Long) r[1]).build())
                                .toList();
                List<HrDashboardResponse.DepartmentHeadcount> headcounts = dashboardRepository.departmentHeadcounts()
                                .stream()
                                .map(r -> HrDashboardResponse.DepartmentHeadcount.builder()
                                                .departmentName((String) r[0]).activeEmployees((Long) r[1]).build())
                                .toList();
                List<HrDashboardResponse.DailyAttendancePoint> dailySeries = dashboardRepository
                                .dailyAttendanceSeries(from, to, null).stream()
                                .map(r -> HrDashboardResponse.DailyAttendancePoint.builder()
                                                .workDate((LocalDate) r[0])
                                                .checkedInCount((Long) r[1])
                                                .lateCount((Long) r[2])
                                                .build())
                                .toList();
                List<ManagerDashboardResponse.LateArrival> lateTop = dashboardRepository
                                .lateArrivalsTop(from, to, 10, null).stream()
                                .map(r -> ManagerDashboardResponse.LateArrival.builder()
                                                .employeeCode((String) r[0]).fullName((String) r[1])
                                                .lateDays((Long) r[2]).build())
                                .toList();
                return HrDashboardResponse.builder()
                                .from(from).to(to)
                                .attendanceByStatus(statusCounts)
                                .headcounts(headcounts)
                                .dailySeries(dailySeries)
                                .lateArrivalsTop(lateTop)
                                .pendingLeaveApprovals(dashboardRepository.pendingLeaveCount())
                                .pendingAdjustmentApprovals(dashboardRepository.pendingAdjustmentCount())
                                .build();
        }

        private UUID resolveScopedDepartment(UUID actorId) {
                if (actorId == null)
                        return null;
                boolean orgWide = employeeRoleRepository.findByEmployeeId(actorId).stream()
                                .map(er -> roleRepository.findById(er.getRoleId()))
                                .flatMap(Optional::stream)
                                .anyMatch(r -> "ADMIN".equals(r.getRoleCode()) || "HR".equals(r.getRoleCode()));
                if (orgWide)
                        return null;
                return employeeRepository.findById(actorId)
                                .map(e -> e.getDepartmentId())
                                .orElse(null);
        }
}
