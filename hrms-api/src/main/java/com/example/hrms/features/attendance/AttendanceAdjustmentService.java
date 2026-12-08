package com.example.hrms.features.attendance;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.attendance.dto.AdjustmentRequest;
import com.example.hrms.features.attendance.dto.AdjustmentResponse;
import com.example.hrms.features.attendance.dto.ApprovalRequest;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.notification.NotificationService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AttendanceAdjustmentService {

    AttendanceAdjustmentRepository adjustmentRepository;
    AttendanceAdjustmentApprovalRepository approvalRepository;
    AttendanceRepository attendanceRepository;
    EmployeeRepository employeeRepository;
    NotificationService notifications;

    /**
     * Employee requests a change to their own attendance record.
     * Employees can never modify the attendance record directly.
     */
    @Transactional
    public AdjustmentResponse request(UUID employeeId, AdjustmentRequest request) {
        Attendance attendance = attendanceRepository.findById(UUID.fromString(request.getAttendanceId()))
                .orElseThrow(() -> new AppException(ErrorCode.ATTENDANCE_NOT_FOUND));
        if (!attendance.getEmployeeId().equals(employeeId))
            throw new AppException(ErrorCode.FORBIDDEN);

        AttendanceAdjustment adj = AttendanceAdjustment.builder()
                .adjustmentId(UUID.randomUUID())
                .attendanceId(attendance.getAttendanceId())
                .employeeId(employeeId)
                .requestedCheckIn(request.getRequestedCheckIn())
                .requestedCheckOut(request.getRequestedCheckOut())
                .reason(request.getReason())
                .status("PENDING")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        var saved = adjustmentRepository.save(adj);
        notifications.adjustmentSubmitted(employeeId, saved.getAdjustmentId());
        return toResponse(saved);
    }

    /**
     * Approval level 1 decision. ERD rule: approver must not be the requester.
     * When APPROVED at the configured final level, the attendance record is
     * updated and the adjustment is closed.
     */
    @Transactional
    public AdjustmentResponse approve(UUID approverId, String adjustmentId, ApprovalRequest request) {
        AttendanceAdjustment adj = adjustmentRepository.findByIdForUpdate(UUID.fromString(adjustmentId))
                .orElseThrow(() -> new AppException(ErrorCode.ADJUSTMENT_NOT_FOUND));
        if (!"PENDING".equals(adj.getStatus()))
            throw new AppException(ErrorCode.ADJUSTMENT_ALREADY_DECIDED);
        if (adj.getEmployeeId().equals(approverId))
            throw new AppException(ErrorCode.FORBIDDEN);
        if (!"APPROVED".equals(request.getDecision()) && !"REJECTED".equals(request.getDecision()))
            throw new AppException(ErrorCode.INVALID_DECISION);

        // one approval row per (adjustment, level)
        long existing = approvalRepository.findByAdjustmentIdOrderByApprovalLevelAsc(adj.getAdjustmentId()).size();
        AttendanceAdjustmentApproval approval = AttendanceAdjustmentApproval.builder()
                .approvalId(UUID.randomUUID())
                .adjustmentId(adj.getAdjustmentId())
                .approverId(approverId)
                .approvalLevel((int) (existing + 1))
                .decision(request.getDecision())
                .comments(request.getComments())
                .decidedAt(Instant.now())
                .build();
        approvalRepository.save(approval);

        if ("APPROVED".equals(request.getDecision())) {
            // single-level workflow: apply the requested times to attendance
            Attendance attendance = attendanceRepository.findById(adj.getAttendanceId())
                    .orElseThrow(() -> new AppException(ErrorCode.ATTENDANCE_NOT_FOUND));
            if (adj.getRequestedCheckIn() != null)
                attendance.setFirstCheckIn(adj.getRequestedCheckIn());
            if (adj.getRequestedCheckOut() != null)
                attendance.setLastCheckOut(adj.getRequestedCheckOut());
            if (attendance.getFirstCheckIn() != null && attendance.getLastCheckOut() != null) {
                attendance.setTotalWorkMinutes((int) Duration.between(
                        attendance.getFirstCheckIn(), attendance.getLastCheckOut()).toMinutes());
            }
            attendance.setStatus("COMPLETED");
            attendance.setUpdatedAt(Instant.now());
            attendanceRepository.save(attendance);
            adj.setStatus("APPROVED");
        } else {
            adj.setStatus("REJECTED");
        }
        adj.setUpdatedAt(Instant.now());
        var saved = adjustmentRepository.save(adj);
        notifications.adjustmentDecided(saved.getEmployeeId(), saved.getAdjustmentId(), "APPROVED".equals(saved.getStatus()));
        return toResponse(saved);
    }

    public List<AdjustmentResponse> myRequests(UUID employeeId) {
        return adjustmentRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId).stream()
                .map(this::toResponse).toList();
    }

    public Page<AdjustmentResponse> pending(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return adjustmentRepository.findByStatusOrderByCreatedAtDesc("PENDING", pageable)
                .map(this::toResponse);
    }

    private AdjustmentResponse toResponse(AttendanceAdjustment a) {
        var emp = employeeRepository.findById(a.getEmployeeId()).orElse(null);
        var att = attendanceRepository.findById(a.getAttendanceId()).orElse(null);
        return AdjustmentResponse.builder()
                .adjustmentId(a.getAdjustmentId().toString())
                .attendanceId(a.getAttendanceId().toString())
                .employeeId(a.getEmployeeId().toString())
                .employeeCode(emp == null ? null : emp.getEmployeeCode())
                .employeeName(emp == null ? null : emp.getFullName())
                .workDate(att == null ? null : att.getWorkDate())
                .requestedCheckIn(a.getRequestedCheckIn())
                .requestedCheckOut(a.getRequestedCheckOut())
                .reason(a.getReason())
                .status(a.getStatus())
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt())
                .build();
    }
}
