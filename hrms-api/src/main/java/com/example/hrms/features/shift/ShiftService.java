package com.example.hrms.features.shift;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.shift.dto.ShiftAssignmentRequest;
import com.example.hrms.features.shift.dto.ShiftAssignmentResponse;
import com.example.hrms.features.shift.dto.WorkShiftRequest;
import com.example.hrms.features.shift.dto.WorkShiftResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ShiftService {

    WorkShiftRepository workShiftRepository;
    EmployeeShiftAssignmentRepository assignmentRepository;
    ShiftAssignmentDayRepository assignmentDayRepository;

    // ---------------- work shifts ----------------

    @Transactional
    public WorkShiftResponse createShift(WorkShiftRequest request) {
        if (workShiftRepository.findByShiftCode(request.getShiftCode()).isPresent())
            throw new AppException(ErrorCode.SHIFT_EXISTED);
        validateShiftTimes(request);
        WorkShift shift = WorkShift.builder()
                .shiftId(UUID.randomUUID())
                .shiftCode(request.getShiftCode())
                .shiftName(request.getShiftName())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .breakMinutes(request.getBreakMinutes())
                .lateGraceMinutes(request.getLateGraceMinutes())
                .earlyLeaveGraceMinutes(request.getEarlyLeaveGraceMinutes())
                .isOvernight(request.getIsOvernight())
                .status("ACTIVE")
                .build();
        return toShiftResponse(workShiftRepository.save(shift));
    }

    @Transactional
    public WorkShiftResponse updateShift(String id, WorkShiftRequest request) {
        WorkShift shift = workShiftRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
        validateShiftTimes(request);
        shift.setShiftName(request.getShiftName());
        shift.setStartTime(request.getStartTime());
        shift.setEndTime(request.getEndTime());
        shift.setBreakMinutes(request.getBreakMinutes());
        shift.setLateGraceMinutes(request.getLateGraceMinutes());
        shift.setEarlyLeaveGraceMinutes(request.getEarlyLeaveGraceMinutes());
        shift.setIsOvernight(request.getIsOvernight());
        return toShiftResponse(workShiftRepository.save(shift));
    }

    public WorkShiftResponse getShift(String id) {
        return toShiftResponse(workShiftRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND)));
    }

    public Page<WorkShiftResponse> searchShifts(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("shiftCode").ascending());
        Page<WorkShift> result;
        if (keyword == null || keyword.isBlank()) {
            result = workShiftRepository.findAll(pageable);
        } else {
            result = workShiftRepository.findByShiftNameContainingIgnoreCase(keyword, pageable);
        }
        return result.map(this::toShiftResponse);
    }

    @Transactional
    public void deleteShift(String id) {
        WorkShift shift = workShiftRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
        long usage = assignmentRepository.countByShiftId(shift.getShiftId());
        if (usage > 0)
            throw new AppException(ErrorCode.SHIFT_IN_USE);
        shift.setStatus("INACTIVE");
        workShiftRepository.save(shift);
    }

    /**
     * ERD rule: end_time <= start_time requires is_overnight=true;
     * break_minutes must be less than total shift duration (overnight aware).
     */
    private void validateShiftTimes(WorkShiftRequest request) {
        boolean crossesMidnight = !request.getEndTime().isAfter(request.getStartTime());
        if (crossesMidnight && !request.getIsOvernight())
            throw new AppException(ErrorCode.SHIFT_OVERNIGHT_REQUIRED);
        int startMin = request.getStartTime().toSecondOfDay() / 60;
        int endMin = request.getEndTime().toSecondOfDay() / 60;
        int durationMin = request.getIsOvernight() ? (24 * 60 - startMin) + endMin : endMin - startMin;
        if (request.getIsOvernight() && !crossesMidnight)
            throw new AppException(ErrorCode.SHIFT_NOT_OVERNIGHT);
        if (durationMin <= 0)
            throw new AppException(ErrorCode.SHIFT_INVALID_DURATION);
        if (request.getBreakMinutes() >= durationMin)
            throw new AppException(ErrorCode.SHIFT_BREAK_TOO_LONG);
        if (request.getBreakMinutes() < 0 || request.getLateGraceMinutes() < 0
                || request.getEarlyLeaveGraceMinutes() < 0)
            throw new AppException(ErrorCode.SHIFT_INVALID_GRACE);
    }

    // ---------------- assignments ----------------

    /**
     * Overlap prevention per ERD rule 11: unique constraints alone are not
     * enough; done in one transaction with a row-locked re-check.
     */
    @Transactional
    public ShiftAssignmentResponse assign(ShiftAssignmentRequest request, UUID assignedBy) {
        UUID employeeId = UUID.fromString(request.getEmployeeId());
        UUID shiftId = UUID.fromString(request.getShiftId());

        workShiftRepository.findActiveById(shiftId, "ACTIVE")
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));

        if (request.getEffectiveTo() != null && request.getEffectiveTo().isBefore(request.getEffectiveFrom()))
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);

        for (Integer d : request.getDaysOfWeek()) {
            if (d == null || d < 1 || d > 7)
                throw new AppException(ErrorCode.INVALID_DAY_OF_WEEK);
        }

        // transaction-time overlap check on the same employee
        List<EmployeeShiftAssignment> overlapping = assignmentRepository.findOverlapping(employeeId,
                request.getEffectiveFrom(),
                request.getEffectiveTo() != null ? request.getEffectiveTo() : LocalDate.of(9999, 12, 31));
        if (!overlapping.isEmpty())
            throw new AppException(ErrorCode.SHIFT_ASSIGNMENT_OVERLAP);

        EmployeeShiftAssignment assignment = EmployeeShiftAssignment.builder()
                .assignmentId(UUID.randomUUID())
                .employeeId(employeeId)
                .shiftId(shiftId)
                .effectiveFrom(request.getEffectiveFrom())
                .effectiveTo(request.getEffectiveTo())
                .assignedBy(assignedBy)
                .createdAt(java.time.Instant.now())
                .build();
        assignment = assignmentRepository.save(assignment);

        for (Integer day : request.getDaysOfWeek()) {
            assignmentDayRepository.save(ShiftAssignmentDay.builder()
                    .assignmentId(assignment.getAssignmentId())
                    .dayOfWeek(day.shortValue())
                    .build());
        }
        return toAssignmentResponse(assignment, request.getDaysOfWeek());
    }

    @Transactional
    public void unassign(String assignmentId) {
        UUID id = UUID.fromString(assignmentId);
        if (!assignmentRepository.existsById(id))
            throw new AppException(ErrorCode.SHIFT_ASSIGNMENT_NOT_FOUND);
        assignmentDayRepository.deleteByAssignmentId(id);
        assignmentRepository.deleteById(id);
    }

    public List<ShiftAssignmentResponse> getEmployeeAssignments(String employeeId) {
        UUID empId = UUID.fromString(employeeId);
        return assignmentRepository.findByEmployeeIdOrderByEffectiveFromDesc(empId).stream()
                .map(this::toAssignmentResponseFull)
                .collect(Collectors.toList());
    }

    /**
     * Work schedule for a date range: resolves which shift applies on each
     * date based on assignment effective window + day_of_week.
     */
    public List<ScheduleEntry> getSchedule(String employeeId, LocalDate from, LocalDate to) {
        if (to.isBefore(from))
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);
        UUID empId = UUID.fromString(employeeId);
        List<EmployeeShiftAssignment> assignments = assignmentRepository.findActiveByEmployee(empId, from, to);
        List<ScheduleEntry> schedule = new java.util.ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            final LocalDate currentDate = d;
            short iso = (short) currentDate.getDayOfWeek().getValue();
            EmployeeShiftAssignment match = assignments.stream()
                    .filter(a -> !a.getEffectiveFrom().isAfter(currentDate))
                    .filter(a -> a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(currentDate))
                    .filter(a -> assignmentDayRepository.existsByAssignmentIdAndDayOfWeek(a.getAssignmentId(), iso))
                    .findFirst()
                    .orElse(null);
            if (match != null) {
                WorkShift shift = workShiftRepository.findById(match.getShiftId())
                        .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
                schedule.add(ScheduleEntry.builder()
                        .workDate(currentDate)
                        .shiftCode(shift.getShiftCode())
                        .shiftName(shift.getShiftName())
                        .startTime(shift.getStartTime())
                        .endTime(shift.getEndTime())
                        .isOvernight(shift.getIsOvernight())
                        .assignmentId(match.getAssignmentId().toString())
                        .build());
            }
        }
        return schedule;
    }

    private ShiftAssignmentResponse toAssignmentResponse(EmployeeShiftAssignment a, Set<Integer> days) {
        return ShiftAssignmentResponse.builder()
                .assignmentId(a.getAssignmentId().toString())
                .employeeId(a.getEmployeeId().toString())
                .shiftId(a.getShiftId().toString())
                .effectiveFrom(a.getEffectiveFrom())
                .effectiveTo(a.getEffectiveTo())
                .assignedBy(a.getAssignedBy())
                .daysOfWeek(days)
                .build();
    }

    private ShiftAssignmentResponse toAssignmentResponseFull(EmployeeShiftAssignment a) {
        Set<Integer> days = assignmentDayRepository.findByAssignmentId(a.getAssignmentId()).stream()
                .map(d -> d.getDayOfWeek().intValue())
                .collect(Collectors.toSet());
        WorkShift shift = workShiftRepository.findById(a.getShiftId()).orElse(null);
        return ShiftAssignmentResponse.builder()
                .assignmentId(a.getAssignmentId().toString())
                .employeeId(a.getEmployeeId().toString())
                .shiftId(a.getShiftId().toString())
                .shiftCode(shift == null ? null : shift.getShiftCode())
                .shiftName(shift == null ? null : shift.getShiftName())
                .effectiveFrom(a.getEffectiveFrom())
                .effectiveTo(a.getEffectiveTo())
                .assignedBy(a.getAssignedBy())
                .daysOfWeek(days)
                .build();
    }

    private WorkShiftResponse toShiftResponse(WorkShift s) {
        return WorkShiftResponse.builder()
                .shiftId(s.getShiftId().toString())
                .shiftCode(s.getShiftCode())
                .shiftName(s.getShiftName())
                .startTime(s.getStartTime())
                .endTime(s.getEndTime())
                .breakMinutes(s.getBreakMinutes())
                .lateGraceMinutes(s.getLateGraceMinutes())
                .earlyLeaveGraceMinutes(s.getEarlyLeaveGraceMinutes())
                .isOvernight(s.getIsOvernight())
                .status(s.getStatus())
                .build();
    }

    @lombok.Data
    @lombok.Builder
    @lombok.AllArgsConstructor
    @lombok.NoArgsConstructor
    @lombok.experimental.FieldDefaults(level = AccessLevel.PRIVATE)
    public static class ScheduleEntry {
        LocalDate workDate;
        String shiftCode;
        String shiftName;
        java.time.LocalTime startTime;
        java.time.LocalTime endTime;
        Boolean isOvernight;
        String assignmentId;
    }
}
