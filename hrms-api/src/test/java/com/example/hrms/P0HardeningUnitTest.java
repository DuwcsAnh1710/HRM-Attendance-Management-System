package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.config.SecurityCacheService;
import com.example.hrms.features.attendance.AttendanceService;
import com.example.hrms.features.attendance.PunchRateLimiter;
import com.example.hrms.features.auth.LoginRateLimiter;
import com.example.hrms.features.dashboard.DashboardRepository;
import com.example.hrms.features.dashboard.DashboardService;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.leave.LeaveRequestRepository;
import com.example.hrms.features.leave.LeaveService;
import com.example.hrms.features.leave.dto.BalanceResponse;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;
import com.example.hrms.features.shift.ShiftService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class P0HardeningUnitTest {

    @Test
    void securityCache_cachesAndEvictsOnDemand() {
        SecurityCacheService cache = new SecurityCacheService(180, 1000);
        UUID empId = UUID.randomUUID();

        AtomicInteger stateLookups = new AtomicInteger(0);
        var state1 = cache.getEmployeeAuthState(empId, () -> {
            stateLookups.incrementAndGet();
            return new SecurityCacheService.EmployeeAuthState("ACTIVE", null);
        });
        var state2 = cache.getEmployeeAuthState(empId, () -> {
            stateLookups.incrementAndGet();
            return new SecurityCacheService.EmployeeAuthState("INACTIVE", null);
        });
        assertEquals(1, stateLookups.get());
        assertEquals("ACTIVE", state1.orElseThrow().status());
        assertEquals("ACTIVE", state2.orElseThrow().status());

        cache.evictEmployeeState(empId);
        var state3 = cache.getEmployeeAuthState(empId, () -> {
            stateLookups.incrementAndGet();
            return new SecurityCacheService.EmployeeAuthState("INACTIVE", Instant.now());
        });
        assertEquals(2, stateLookups.get());
        assertEquals("INACTIVE", state3.orElseThrow().status());

        AtomicInteger authLookups = new AtomicInteger(0);
        Set<GrantedAuthority> a1 = cache.getEmployeeAuthorities(empId, () -> {
            authLookups.incrementAndGet();
            return Set.of("ROLE_EMPLOYEE");
        });
        cache.getEmployeeAuthorities(empId, () -> {
            authLookups.incrementAndGet();
            return Set.of("ROLE_ADMIN");
        });
        assertEquals(1, authLookups.get());
        assertEquals(1, a1.size());

        cache.evictEmployeeAuthorities(empId);
        Set<GrantedAuthority> a2 = cache.getEmployeeAuthorities(empId, () -> {
            authLookups.incrementAndGet();
            return Set.of("ROLE_ADMIN", "RBAC_MANAGE");
        });
        assertEquals(2, authLookups.get());
        assertEquals(2, a2.size());

        assertFalse(cache.isTokenInvalidated("jti-1", () -> false));
        cache.markTokenInvalidated("jti-1");
        assertTrue(cache.isTokenInvalidated("jti-1", () -> false));
    }

    @Test
    void loginRateLimiter_blocksAfterMaxAttempts() {
        LoginRateLimiter limiter = new LoginRateLimiter(true, 3, 300);
        limiter.checkAndRecord("10.0.0.1", "user@hrms.local");
        limiter.checkAndRecord("10.0.0.1", "user@hrms.local");
        limiter.checkAndRecord("10.0.0.1", "user@hrms.local");

        AppException ex = assertThrows(AppException.class,
                () -> limiter.checkAndRecord("10.0.0.1", "user@hrms.local"));
        assertEquals(ErrorCode.LOGIN_RATE_LIMITED, ex.getErrorCode());

        // Different IP is still allowed
        assertDoesNotThrow(() -> limiter.checkAndRecord("10.0.0.2", "user@hrms.local"));
    }

    @Test
    void punchRateLimiter_blocksRapidRepeat() {
        PunchRateLimiter limiter = new PunchRateLimiter();
        UUID empId = UUID.randomUUID();
        assertDoesNotThrow(() -> limiter.check(empId));
        AppException ex = assertThrows(AppException.class, () -> limiter.check(empId));
        assertEquals(ErrorCode.PUNCH_RATE_LIMITED, ex.getErrorCode());
    }

    @Test
    void dashboardService_usesCountQueryAndBusinessZone() {
        DashboardRepository dashboardRepo = mock(DashboardRepository.class);
        LeaveRequestRepository leaveRepo = mock(LeaveRequestRepository.class);
        ShiftService shiftService = mock(ShiftService.class);
        LeaveService leaveService = mock(LeaveService.class);
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        EmployeeRoleRepository empRoleRepo = mock(EmployeeRoleRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);

        DashboardService service = new DashboardService(
                dashboardRepo, leaveRepo, shiftService, leaveService, empRepo, empRoleRepo, roleRepo);

        UUID empId = UUID.randomUUID();
        LocalDate today = LocalDate.now(AttendanceService.BUSINESS_ZONE);
        when(dashboardRepo.employeeAttendanceStats(empId, today.minusDays(7), today)).thenReturn(List.of());
        when(shiftService.getSchedule(empId.toString(), today, today)).thenReturn(List.of());
        when(leaveRepo.countByEmployeeIdAndStatus(empId, "PENDING")).thenReturn(4L);
        when(leaveService.myBalances(empId, today.getYear()))
                .thenReturn(BalanceResponse.builder().entries(List.of()).build());

        var resp = service.employeeDashboard(empId, today.minusDays(7), today);

        assertEquals(4, resp.getPendingLeaveRequests());
        assertEquals(today, resp.getToday());
        verify(leaveRepo).countByEmployeeIdAndStatus(empId, "PENDING");
        verify(leaveRepo, never()).findByEmployeeIdOrderByCreatedAtDesc(any());
    }
}
