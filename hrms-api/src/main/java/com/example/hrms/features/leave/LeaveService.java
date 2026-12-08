package com.example.hrms.features.leave;

import com.example.hrms.features.audit.AdminAuditLogService;
import com.example.hrms.features.notification.NotificationService;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.hr.DepartmentRepository;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.leave.dto.BalanceResponse;
import com.example.hrms.features.leave.dto.DecisionDto;
import com.example.hrms.features.leave.dto.LeaveRequestDto;
import com.example.hrms.features.leave.dto.LeaveRequestResponse;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;
import com.example.hrms.features.shift.EmployeeShiftAssignment;
import com.example.hrms.features.shift.EmployeeShiftAssignmentRepository;
import com.example.hrms.features.shift.ShiftAssignmentDayRepository;
import com.example.hrms.features.shift.WorkShift;
import com.example.hrms.features.shift.WorkShiftRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Leave management per ERD 3.0 §8:
 * - rule 9: never deduct on submission; USAGE ledger written only on approval
 * - cancel/refund appends a new REFUND transaction (append-only ledger)
 * - rule 12 LIMITATION: total_days is computed from the employee's OWN shift
 * schedule only — company holidays are NOT excluded because ERD 3.0 has no
 * holiday calendar (planned for ERD 3.1, see HolidayCalendarProvider below).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LeaveService {
    private final AdminAuditLogService audit;
    NotificationService notifications;

    LeaveTypeRepository leaveTypeRepository;
    LeaveRequestRepository requestRepository;
    LeaveBalanceRepository balanceRepository;
    LeaveApprovalRepository approvalRepository;
    LeaveBalanceTransactionRepository transactionRepository;
    EmployeeShiftAssignmentRepository assignmentRepository;
    ShiftAssignmentDayRepository assignmentDayRepository;
    WorkShiftRepository workShiftRepository;
    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    EmployeeRoleRepository employeeRoleRepository;
    RoleRepository roleRepository;
    JdbcTemplate jdbcTemplate;

    /**
     * Extension point for ERD 3.1 holiday calendar. Returns 0 for now — the
     * total_days calculation only counts days the employee's shift schedule
     * covers; it does NOT exclude company holidays.
     */
    interface HolidayCalendarProvider {
        default boolean isHoliday(LocalDate date) {
            return false;
        }
    }

    // ==================== submit ====================

    @Transactional
    public LeaveRequestResponse submit(UUID employeeId, LeaveRequestDto request) {
        LeaveType type = leaveTypeRepository.findById(UUID.fromString(request.getLeaveTypeId()))
                .filter(t -> "ACTIVE".equals(t.getStatus()))
                .orElseThrow(() -> new AppException(ErrorCode.LEAVE_TYPE_NOT_FOUND));

        if (request.getEndDate().isBefore(request.getStartDate()))
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);

        String startPeriod = periodOrDefault(request.getStartPeriod());
        String endPeriod = periodOrDefault(request.getEndPeriod());

        // overlapping own PENDING/APPROVED request
        var overlaps = requestRepository.findOverlapping(employeeId, request.getStartDate(), request.getEndDate());
        if (!overlaps.isEmpty())
            throw new AppException(ErrorCode.LEAVE_OVERLAP);

        BigDecimal totalDays = computeTotalDays(employeeId, request.getStartDate(), request.getEndDate(),
                startPeriod, endPeriod);
        if (totalDays.compareTo(BigDecimal.ZERO) <= 0)
            throw new AppException(ErrorCode.LEAVE_NO_WORKING_DAYS);

        LeaveRequest lr = LeaveRequest.builder()
                .requestId(UUID.randomUUID())
                .employeeId(employeeId)
                .leaveTypeId(type.getLeaveTypeId())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .startPeriod(startPeriod)
                .endPeriod(endPeriod)
                .totalDays(totalDays)
                .reason(request.getReason())
                .status("PENDING")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        var saved = requestRepository.save(lr);
        notifications.leaveSubmitted(employeeId, saved.getRequestId());
        return toResponse(saved, type);
    }

    @Transactional
    public LeaveRequestResponse cancel(UUID employeeId, String requestId) {
        LeaveRequest lr = requestRepository.findByIdForUpdate(UUID.fromString(requestId))
                .orElseThrow(() -> new AppException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        if (!lr.getEmployeeId().equals(employeeId))
            throw new AppException(ErrorCode.FORBIDDEN);
        if (!"PENDING".equals(lr.getStatus()) && !"APPROVED".equals(lr.getStatus()))
            throw new AppException(ErrorCode.LEAVE_ALREADY_DECIDED);

        // refund approved usage before cancelling (append-only ledger)
        if ("APPROVED".equals(lr.getStatus())) {
            refund(lr, employeeId);
        }
        lr.setStatus("CANCELLED");
        lr.setUpdatedAt(Instant.now());
        return toResponse(requestRepository.save(lr), typeOf(lr));
    }

    // ==================== decision ====================

    /**
     * Approve/reject at level 1. On APPROVED: balance is updated and a USAGE
     * transaction is written in the SAME database transaction (ERD rule 9).
     */
    @Transactional
    public LeaveRequestResponse decide(UUID approverId, String requestId, DecisionDto decision) {
        LeaveRequest lr = requestRepository.findByIdForUpdate(UUID.fromString(requestId))
                .orElseThrow(() -> new AppException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        if (!"PENDING".equals(lr.getStatus()))
            throw new AppException(ErrorCode.LEAVE_ALREADY_DECIDED);
        if (lr.getEmployeeId().equals(approverId))
            throw new AppException(ErrorCode.FORBIDDEN);
        boolean approved;
        if ("APPROVED".equals(decision.getDecision()))
            approved = true;
        else if ("REJECTED".equals(decision.getDecision()))
            approved = false;
        else
            throw new AppException(ErrorCode.INVALID_DECISION);

        // one approval row per (request, level)
        int level = approvalRepository.findByRequestIdOrderByApprovalLevelAsc(lr.getRequestId()).size() + 1;
        approvalRepository.save(LeaveApproval.builder()
                .approvalId(UUID.randomUUID())
                .requestId(lr.getRequestId())
                .approverId(approverId)
                .approvalLevel(level)
                .decision(approved ? "APPROVED" : "REJECTED")
                .comments(decision.getComments())
                .decidedAt(Instant.now())
                .build());

        if (approved) {
            deduct(lr, approverId);
            lr.setStatus("APPROVED");
        } else {
            lr.setStatus("REJECTED");
        }
        lr.setUpdatedAt(Instant.now());
        var saved = requestRepository.save(lr);
        notifications.leaveDecided(saved.getEmployeeId(), saved.getRequestId(), approved);
        return toResponse(saved, typeOf(saved));
    }

    /**
     * Deduct from balance + append USAGE ledger entry atomically.
     * Throws when remaining balance is insufficient → whole txn rolls back.
     */
    private void deduct(LeaveRequest lr, UUID actorId) {
        int year = lr.getStartDate().getYear();
        LeaveBalance balance = balanceRepository
                .findByEmployeeIdAndLeaveTypeIdAndBalanceYear(lr.getEmployeeId(), lr.getLeaveTypeId(), year)
                .orElseThrow(() -> new AppException(ErrorCode.LEAVE_BALANCE_NOT_FOUND));

        if (balance.getRemainingDays().compareTo(lr.getTotalDays()) < 0)
            throw new AppException(ErrorCode.LEAVE_INSUFFICIENT_BALANCE);

        balance.setUsedDays(balance.getUsedDays().add(lr.getTotalDays()));
        balance.setRemainingDays(balance.getRemainingDays().subtract(lr.getTotalDays()));
        balanceRepository.save(balance);

        transactionRepository.save(LeaveBalanceTransaction.builder()
                .transactionId(UUID.randomUUID())
                .balanceId(balance.getBalanceId())
                .requestId(lr.getRequestId())
                .transactionType("USAGE")
                .daysChanged(lr.getTotalDays().negate())
                .description("Leave request " + lr.getRequestId())
                .createdBy(actorId)
                .createdAt(Instant.now())
                .build());
    }

    /** Refund on cancel: new REFUND ledger entry, ledger stays append-only. */
    private void refund(LeaveRequest lr, UUID actorId) {
        int year = lr.getStartDate().getYear();
        LeaveBalance balance = balanceRepository
                .findByEmployeeIdAndLeaveTypeIdAndBalanceYear(lr.getEmployeeId(), lr.getLeaveTypeId(), year)
                .orElse(null);
        if (balance == null)
            return; // nothing to refund

        balance.setUsedDays(balance.getUsedDays().subtract(lr.getTotalDays()));
        balance.setRemainingDays(balance.getRemainingDays().add(lr.getTotalDays()));
        balanceRepository.save(balance);

        transactionRepository.save(LeaveBalanceTransaction.builder()
                .transactionId(UUID.randomUUID())
                .balanceId(balance.getBalanceId())
                .requestId(lr.getRequestId())
                .transactionType("REFUND")
                .daysChanged(lr.getTotalDays())
                .description("Refund for cancelled request " + lr.getRequestId())
                .createdBy(actorId)
                .createdAt(Instant.now())
                .build());
    }

    // ==================== queries ====================

    public List<LeaveRequestResponse> myRequests(UUID employeeId) {
        return requestRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId).stream()
                .map(r -> toResponse(r, typeOf(r))).toList();
    }

    public Page<LeaveRequestResponse> pending(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return requestRepository.findByStatusOrderByCreatedAtDesc("PENDING", pageable)
                .map(r -> toResponse(r, typeOf(r)));
    }

    public Page<LeaveRequestResponse> manage(UUID actorId, String status, String keyword, int page, int size) {
        boolean orgWide = employeeRoleRepository.findByEmployeeId(actorId).stream()
                .map(er -> roleRepository.findById(er.getRoleId()))
                .flatMap(java.util.Optional::stream)
                .anyMatch(r -> "ADMIN".equals(r.getRoleCode()) || "HR".equals(r.getRoleCode()));

        UUID scopedDeptId = null;
        if (!orgWide) {
            var actor = employeeRepository.findById(actorId)
                    .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
            if (actor.getDepartmentId() == null) {
                return Page.empty(PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200)));
            }
            scopedDeptId = actor.getDepartmentId();
        }

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (scopedDeptId != null) {
            where.append(" AND e.department_id = ?::uuid");
            params.add(scopedDeptId.toString());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) {
            where.append(" AND lr.status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(e.full_name) LIKE ? OR LOWER(e.employee_code) LIKE ? OR LOWER(lr.reason) LIKE ?)");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        String fromSql = """
                FROM leave_requests lr
                JOIN employees e ON e.employee_id = lr.employee_id
                LEFT JOIN departments d ON d.department_id = e.department_id
                JOIN leave_types lt ON lt.leave_type_id = lr.leave_type_id
                LEFT JOIN LATERAL (
                    SELECT la.approver_id, app.full_name AS approver_name, la.comments, la.decided_at
                    FROM leave_approvals la
                    JOIN employees app ON app.employee_id = la.approver_id
                    WHERE la.request_id = lr.request_id
                    ORDER BY la.approval_level DESC
                    LIMIT 1
                ) ap ON TRUE
                """ + where;

        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long totalElements = total == null ? 0L : total;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);
        int offset = safePage * safeSize;

        List<Object> rowParams = new ArrayList<>(params);
        rowParams.add(safeSize);
        rowParams.add(offset);

        String selectSql = """
                SELECT lr.request_id::text,
                       lr.employee_id::text,
                       e.employee_code,
                       e.full_name AS employee_name,
                       e.department_id::text,
                       d.department_name,
                       lr.leave_type_id::text,
                       lt.type_code,
                       lt.type_name,
                       lr.start_date,
                       lr.end_date,
                       lr.start_period,
                       lr.end_period,
                       lr.total_days,
                       lr.reason,
                       lr.status,
                       ap.approver_id::text,
                       ap.approver_name,
                       ap.comments AS decision_comment,
                       ap.decided_at,
                       lr.created_at,
                       lr.updated_at
                """ + fromSql + " ORDER BY lr.created_at DESC LIMIT ? OFFSET ?";

        List<LeaveRequestResponse> items = jdbcTemplate.query(selectSql, (rs, idx) -> {
            Date sd = rs.getDate("start_date");
            Date ed = rs.getDate("end_date");
            Timestamp decided = rs.getTimestamp("decided_at");
            Timestamp created = rs.getTimestamp("created_at");
            Timestamp updated = rs.getTimestamp("updated_at");
            return LeaveRequestResponse.builder()
                    .requestId(rs.getString("request_id"))
                    .employeeId(rs.getString("employee_id"))
                    .employeeCode(rs.getString("employee_code"))
                    .employeeName(rs.getString("employee_name"))
                    .departmentId(rs.getString("department_id"))
                    .departmentName(rs.getString("department_name"))
                    .leaveTypeId(rs.getString("leave_type_id"))
                    .typeCode(rs.getString("type_code"))
                    .typeName(rs.getString("type_name"))
                    .startDate(sd == null ? null : sd.toLocalDate())
                    .endDate(ed == null ? null : ed.toLocalDate())
                    .startPeriod(rs.getString("start_period"))
                    .endPeriod(rs.getString("end_period"))
                    .totalDays(rs.getBigDecimal("total_days"))
                    .reason(rs.getString("reason"))
                    .status(rs.getString("status"))
                    .approverId(rs.getString("approver_id"))
                    .approverName(rs.getString("approver_name"))
                    .decisionComment(rs.getString("decision_comment"))
                    .decidedAt(decided == null ? null : decided.toInstant())
                    .createdAt(created == null ? null : created.toInstant())
                    .updatedAt(updated == null ? null : updated.toInstant())
                    .build();
        }, rowParams.toArray());

        return new PageImpl<>(items, PageRequest.of(safePage, safeSize), totalElements);
    }

    public BalanceResponse myBalances(UUID employeeId, int year) {
        List<LeaveBalance> balances = balanceRepository.findByEmployeeIdAndBalanceYear(employeeId, year);
        List<BalanceResponse.Entry> entries = balances.stream().map(b -> {
            LeaveType t = leaveTypeRepository.findById(b.getLeaveTypeId()).orElse(null);
            return BalanceResponse.Entry.builder()
                    .leaveTypeId(b.getLeaveTypeId().toString())
                    .typeCode(t == null ? null : t.getTypeCode())
                    .typeName(t == null ? null : t.getTypeName())
                    .allocatedDays(b.getAllocatedDays())
                    .usedDays(b.getUsedDays())
                    .remainingDays(b.getRemainingDays())
                    .build();
        }).toList();
        return BalanceResponse.builder()
                .employeeId(employeeId.toString())
                .balanceYear(year)
                .entries(entries)
                .build();
    }

    public List<LeaveBalanceTransaction> myLedger(UUID employeeId, int year) {
        List<UUID> balanceIds = balanceRepository.findByEmployeeIdAndBalanceYear(employeeId, year)
                .stream().map(LeaveBalance::getBalanceId).toList();
        return transactionRepository.findByBalanceIdInOrderByCreatedAtDesc(balanceIds);
    }

    /**
     * HR allocates/adjusts quota for the year. Creates or updates the balance
     * row and writes an ALLOCATION/ADJUSTMENT ledger entry.
     */
    @Transactional
    public BalanceResponse.Entry allocate(UUID employeeId, String leaveTypeId, int year, BigDecimal days,
            UUID actorId) {
        LeaveType type = leaveTypeRepository.findById(UUID.fromString(leaveTypeId))
                .orElseThrow(() -> new AppException(ErrorCode.LEAVE_TYPE_NOT_FOUND));
        LeaveBalance balance = balanceRepository
                .findByEmployeeIdAndLeaveTypeIdAndBalanceYear(employeeId, type.getLeaveTypeId(), year)
                .orElse(null);
        boolean create = balance == null;
        BigDecimal delta;
        if (create) {
            balance = LeaveBalance.builder()
                    .balanceId(UUID.randomUUID())
                    .employeeId(employeeId)
                    .leaveTypeId(type.getLeaveTypeId())
                    .balanceYear(year)
                    .allocatedDays(days)
                    .usedDays(BigDecimal.ZERO)
                    .remainingDays(days)
                    .build();
            delta = days;
        } else {
            delta = days.subtract(balance.getAllocatedDays());
            BigDecimal newRemaining = balance.getRemainingDays().add(delta);
            if (newRemaining.compareTo(BigDecimal.ZERO) < 0)
                throw new AppException(ErrorCode.LEAVE_INSUFFICIENT_BALANCE);
            balance.setAllocatedDays(days);
            balance.setRemainingDays(newRemaining);
        }
        balanceRepository.save(balance);

        transactionRepository.save(LeaveBalanceTransaction.builder()
                .transactionId(UUID.randomUUID())
                .balanceId(balance.getBalanceId())
                .requestId(null)
                .transactionType(create ? "ALLOCATION" : "ADJUSTMENT")
                .daysChanged(delta)
                .description("Quota set to " + days + " for " + year)
                .createdBy(actorId)
                .createdAt(Instant.now())
                .build());

        audit.record("LEAVE_BALANCE_ADJUSTED", "LEAVE_BALANCE", balance.getBalanceId(),
                "Leave quota set by management",
                java.util.Map.of("employeeId", employeeId, "year", year, "daysChanged", delta));
        return BalanceResponse.Entry.builder()
                .leaveTypeId(type.getLeaveTypeId().toString())
                .typeCode(type.getTypeCode())
                .typeName(type.getTypeName())
                .allocatedDays(balance.getAllocatedDays())
                .usedDays(balance.getUsedDays())
                .remainingDays(balance.getRemainingDays())
                .build();
    }

    // ==================== helpers ====================

    /**
     * total_days from the employee's own shift schedule:
     * full scheduled day = 1.0, MORNING/AFTERNOON boundary = 0.5.
     * LIMITATION: company holidays NOT excluded (ERD 3.0 has no holiday table).
     */
    private BigDecimal computeTotalDays(UUID employeeId, LocalDate start, LocalDate end, String startPeriod,
            String endPeriod) {
        List<EmployeeShiftAssignment> assignments = assignmentRepository.findActiveByEmployee(employeeId, start, end);
        BigDecimal total = BigDecimal.ZERO;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            final LocalDate date = d;
            short iso = (short) date.getDayOfWeek().getValue();
            boolean scheduled = assignments.stream()
                    .anyMatch(a -> !a.getEffectiveFrom().isAfter(date)
                            && (a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(date))
                            && assignmentDayRepository.existsByAssignmentIdAndDayOfWeek(a.getAssignmentId(), iso));
            if (!scheduled)
                continue; // non-working day per schedule

            if (date.equals(start) && "AFTERNOON".equals(startPeriod))
                total = total.add(new BigDecimal("0.5"));
            else if (date.equals(end) && "MORNING".equals(endPeriod))
                total = total.add(new BigDecimal("0.5"));
            else if (start.equals(end) && "MORNING".equals(startPeriod) && "AFTERNOON".equals(endPeriod))
                total = total.add(BigDecimal.ONE);
            else
                total = total.add(BigDecimal.ONE);
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private String periodOrDefault(String p) {
        if (p == null || p.isBlank())
            return "FULL_DAY";
        if (!List.of("FULL_DAY", "MORNING", "AFTERNOON").contains(p))
            throw new AppException(ErrorCode.INVALID_LEAVE_PERIOD);
        return p;
    }

    private LeaveType typeOf(LeaveRequest lr) {
        return leaveTypeRepository.findById(lr.getLeaveTypeId()).orElse(null);
    }

    private LeaveRequestResponse toResponse(LeaveRequest lr, LeaveType type) {
        var emp = employeeRepository.findById(lr.getEmployeeId()).orElse(null);
        String deptId = emp != null && emp.getDepartmentId() != null ? emp.getDepartmentId().toString() : null;
        String deptName = emp != null && emp.getDepartmentId() != null
                ? departmentRepository.findById(emp.getDepartmentId()).map(d -> d.getDepartmentName()).orElse(null)
                : null;
        var approvals = approvalRepository.findByRequestIdOrderByApprovalLevelAsc(lr.getRequestId());
        var latestApproval = approvals.isEmpty() ? null : approvals.get(approvals.size() - 1);
        String approverName = latestApproval == null ? null
                : employeeRepository.findById(latestApproval.getApproverId())
                        .map(e -> e.getFullName()).orElse(null);

        return LeaveRequestResponse.builder()
                .requestId(lr.getRequestId().toString())
                .employeeId(lr.getEmployeeId().toString())
                .employeeCode(emp == null ? null : emp.getEmployeeCode())
                .employeeName(emp == null ? null : emp.getFullName())
                .departmentId(deptId)
                .departmentName(deptName)
                .leaveTypeId(lr.getLeaveTypeId().toString())
                .typeCode(type == null ? null : type.getTypeCode())
                .typeName(type == null ? null : type.getTypeName())
                .startDate(lr.getStartDate())
                .endDate(lr.getEndDate())
                .startPeriod(lr.getStartPeriod())
                .endPeriod(lr.getEndPeriod())
                .totalDays(lr.getTotalDays())
                .reason(lr.getReason())
                .status(lr.getStatus())
                .approverId(latestApproval == null ? null : latestApproval.getApproverId().toString())
                .approverName(approverName)
                .decisionComment(latestApproval == null ? null : latestApproval.getComments())
                .decidedAt(latestApproval == null ? null : latestApproval.getDecidedAt())
                .createdAt(lr.getCreatedAt())
                .updatedAt(lr.getUpdatedAt())
                .build();
    }
}
