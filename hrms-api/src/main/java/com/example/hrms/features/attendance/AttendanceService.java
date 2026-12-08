package com.example.hrms.features.attendance;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.attendance.dto.AttendanceStatusResponse;
import com.example.hrms.features.attendance.dto.ManageAttendanceItemResponse;
import com.example.hrms.features.attendance.dto.PunchRequest;
import com.example.hrms.features.attendance.dto.PunchResponse;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;
import com.example.hrms.features.biometric.BiometricService;
import com.example.hrms.features.biometric.EmployeeBiometricProfileRepository;
import com.example.hrms.features.biometric.FaceVerificationService;
import com.example.hrms.features.biometric.RegisteredDeviceRepository;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.location.AttendancePolicyLocationRepository;
import com.example.hrms.features.location.AttendancePolicyRepository;
import com.example.hrms.features.shift.EmployeeShiftAssignment;
import com.example.hrms.features.shift.EmployeeShiftAssignmentRepository;
import com.example.hrms.features.shift.ShiftAssignmentDayRepository;
import com.example.hrms.features.shift.WorkShift;
import com.example.hrms.features.shift.WorkShiftRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Timezone rule: timestamps are stored in UTC (TIMESTAMPTZ); the business day
 * and shift times are evaluated in the company timezone (Asia/Ho_Chi_Minh).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AttendanceService {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    AttendanceRepository attendanceRepository;
    AttendanceManageRepository attendanceManageRepository;
    CheckinAttemptRepository attemptRepository;
    AttendanceEventRepository eventRepository;
    EmployeeShiftAssignmentRepository assignmentRepository;
    ShiftAssignmentDayRepository assignmentDayRepository;
    WorkShiftRepository workShiftRepository;
    AttendancePolicyRepository policyRepository;
    AttendancePolicyLocationRepository policyLocationRepository;
    RegisteredDeviceRepository deviceRepository;
    EmployeeBiometricProfileRepository biometricProfileRepository;
    EmployeeRepository employeeRepository;
    EmployeeRoleRepository employeeRoleRepository;
    RoleRepository roleRepository;
    CheckinAttemptAuditService attemptAuditService;
    BiometricService biometricService;
    FaceVerificationService faceVerificationService;
    PunchRateLimiter rateLimiter;

    /**
     * Current attendance state for the authenticated employee, in business day
     * terms.
     */
    public AttendanceStatusResponse status(UUID employeeId) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        short iso = (short) today.getDayOfWeek().getValue();

        Optional<EmployeeShiftAssignment> assignment = assignmentRepository
                .findActiveByEmployee(employeeId, today, today)
                .stream()
                .filter(a -> assignmentDayRepository.existsByAssignmentIdAndDayOfWeek(a.getAssignmentId(), iso))
                .findFirst();

        if (assignment.isEmpty()) {
            return AttendanceStatusResponse.builder()
                    .workDate(today).hasAssignmentToday(false).nextAction("NONE")
                    .build();
        }

        EmployeeShiftAssignment a = assignment.get();
        WorkShift shift = workShiftRepository.findById(a.getShiftId())
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));

        // overnight shift uses the start date as work_date
        LocalDate workDate = a.getEffectiveFrom().isAfter(today) ? today : resolveWorkDate(today, shift);

        Optional<Attendance> attendance = attendanceRepository
                .findByEmployeeIdAndShiftIdAndWorkDate(employeeId, shift.getShiftId(), workDate);

        String nextAction = attendance.isEmpty() ? "CHECK_IN"
                : "COMPLETED".equals(attendance.get().getStatus()) ? "NONE"
                        : attendance.get().getLastCheckOut() == null ? "CHECK_OUT" : "NONE";

        // geofence info from the active policy
        var policy = policyRepository.findActiveByDate(today).orElse(null);
        String locationName = null;
        Integer radius = null;
        if (policy != null) {
            var geofences = policyLocationRepository.findActiveGeofences(policy.getPolicyId(), today);
            if (!geofences.isEmpty()) {
                locationName = geofences.getFirst().getLocationName();
                radius = geofences.getFirst().getAllowedRadiusMeters();
            }
        }

        return AttendanceStatusResponse.builder()
                .workDate(workDate)
                .shiftId(shift.getShiftId().toString())
                .shiftCode(shift.getShiftCode())
                .shiftName(shift.getShiftName())
                .shiftStart(shift.getStartTime())
                .shiftEnd(shift.getEndTime())
                .isOvernight(shift.getIsOvernight())
                .hasAssignmentToday(true)
                .attendanceId(attendance.map(x -> x.getAttendanceId().toString()).orElse(null))
                .attendanceStatus(attendance.map(x -> x.getStatus()).orElse(null))
                .firstCheckIn(attendance.map(x -> x.getFirstCheckIn()).orElse(null))
                .lastCheckOut(attendance.map(x -> x.getLastCheckOut()).orElse(null))
                .nextAction(nextAction)
                .locationName(locationName)
                .allowedRadiusMeters(radius)
                .build();
    }

    /**
     * Check-in / check-out. Verifies GPS server-side against the active
     * policy geofence; records every attempt (success or failure) in
     * checkin_attempts; creates an attendance_event only on success
     * (UNIQUE(attempt_id) = idempotency guard).
     */
    @Transactional
    public PunchResponse punch(UUID employeeId, boolean checkIn, PunchRequest request, float[] faceEmbedding) {
        var employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (!"ACTIVE".equals(employee.getStatus())) {
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        }
        // double-submit protection: replayed client request returns the same outcome
        if (request.getClientRequestId() != null && !request.getClientRequestId().isBlank()) {
            var existing = attemptRepository.findByClientRequestId(request.getClientRequestId());
            if (existing.isPresent()) {
                var prior = existing.get();
                Attendance priorAttendance = prior.getAttendanceId() == null ? null
                        : attendanceRepository.findById(prior.getAttendanceId()).orElse(null);
                return toResponse(prior, priorAttendance, prior.getAttemptedAt());
            }
        }
        // simple throttle: 1 punch / 30s per employee
        rateLimiter.check(employeeId);

        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        short iso = (short) today.getDayOfWeek().getValue();

        var assignmentOpt = assignmentRepository.findActiveByEmployee(employeeId, today, today).stream()
                .filter(a -> assignmentDayRepository.existsByAssignmentIdAndDayOfWeek(a.getAssignmentId(), iso))
                .findFirst();
        CheckinAttempt attempt = CheckinAttempt.builder()
                .attemptId(UUID.randomUUID())
                .clientRequestId(request.getClientRequestId())
                .employeeId(employeeId)
                .punchType(checkIn ? "CHECK_IN" : "CHECK_OUT")
                .verificationMethod("GPS")
                .livenessStatus("NOT_RUN")
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .gpsAccuracyMeters(request.getGpsAccuracyMeters())
                .attemptedAt(Instant.now())
                .build();

        if (assignmentOpt.isEmpty()) {
            attempt.setGpsStatus("UNAVAILABLE");
            attempt.setResultStatus("FAILED");
            attempt.setFailureReason("NO_SHIFT_ASSIGNED_TODAY");
            attemptAuditService.recordFailure(attempt);
            throw new AppException(ErrorCode.NO_SHIFT_TODAY);
        }

        EmployeeShiftAssignment assignment = assignmentOpt.get();
        WorkShift shift = workShiftRepository.findById(assignment.getShiftId())
                .orElseThrow(() -> new AppException(ErrorCode.SHIFT_NOT_FOUND));
        LocalDate workDate = resolveWorkDate(today, shift);

        var policyOpt = policyRepository.findActiveByDate(today);
        if (policyOpt.isEmpty()) {
            attempt.setGpsStatus("UNAVAILABLE");
            attempt.setResultStatus("FAILED");
            attempt.setFailureReason("NO_ACTIVE_POLICY");
            attemptAuditService.recordFailure(attempt);
            throw new AppException(ErrorCode.NO_ACTIVE_POLICY);
        }
        var policy = policyOpt.get();
        attempt.setPolicyId(policy.getPolicyId());

        // GPS verification: accuracy first, then distance (Haversine)
        if (policy.getRequireGps()) {
            if (request.getGpsAccuracyMeters().doubleValue() > policy.getMaxGpsAccuracyMeters()) {
                attempt.setLocationId(null);
                attempt.setGpsStatus("INACCURATE");
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("GPS_ACCURACY_EXCEEDED");
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.GPS_ACCURACY_EXCEEDED);
            }
            var policyLocations = policyLocationRepository.findActiveGeofences(policy.getPolicyId(), today);
            if (policyLocations.isEmpty()) {
                attempt.setGpsStatus("UNAVAILABLE");
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("NO_GEOFENCE_CONFIGURED");
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.NO_GEOFENCE);
            }
            var closest = policyLocations.stream()
                    .map(location -> new GeofenceDistance(location, haversineMeters(
                            request.getLatitude().doubleValue(), request.getLongitude().doubleValue(),
                            location.getLatitude().doubleValue(), location.getLongitude().doubleValue())))
                    .min(Comparator.comparing(GeofenceDistance::outside).thenComparingDouble(GeofenceDistance::meters))
                    .orElseThrow();
            attempt.setLocationId(closest.location().getLocationId());
            attempt.setDistanceFromLocationMeters(BigDecimal.valueOf(closest.meters()));

            if (closest.outside()) {
                attempt.setGpsStatus("FAILED");
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("OUTSIDE_GEOFENCE");
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.OUTSIDE_GEOFENCE);
            }
            attempt.setGpsStatus("PASSED");
        } else {
            attempt.setGpsStatus("NOT_REQUIRED");
        }

        // ============ face verification (policy-driven) ============
        if (policy.getRequireFace()) {
            // consent check first
            if (!biometricService.hasValidConsent(employeeId)) {
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("BIOMETRIC_CONSENT_REQUIRED");
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.BIOMETRIC_CONSENT_REQUIRED);
            }
            var profileOpt = biometricProfileRepository.findActiveProfile(employeeId);
            if (profileOpt.isEmpty()) {
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("NO_ACTIVE_BIOMETRIC_PROFILE");
                attempt.setProfileId(null);
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND);
            }
            attempt.setProfileId(profileOpt.get().getProfileId());

            FaceVerificationService.Result result;
            if (request.getFaceImageBase64() != null && !request.getFaceImageBase64().isBlank()) {
                byte[] probeBytes;
                try {
                    probeBytes = java.util.Base64.getDecoder().decode(request.getFaceImageBase64());
                } catch (IllegalArgumentException e) {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_IMAGE_INVALID");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_IMAGE_INVALID);
                }
                result = faceVerificationService.verifyImage(
                        employeeId,
                        probeBytes,
                        request.getFaceImageMimeType(),
                        Boolean.TRUE.equals(policy.getRequireLiveness()),
                        request.getClientRequestId());
                attempt.setLivenessStatus(Boolean.TRUE.equals(policy.getRequireLiveness())
                        ? (result.status() == FaceVerificationService.Status.LIVENESS_FAILED ? "FAILED"
                                : result.status() == FaceVerificationService.Status.NOT_IMPLEMENTED ? "NOT_RUN"
                                        : "PASSED")
                        : "NOT_RUN");
            } else {
                if (policy.getRequireLiveness()) {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_IMAGE_INVALID");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_IMAGE_INVALID);
                }
                if (faceEmbedding == null || faceEmbedding.length == 0) {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_EMBEDDING_REQUIRED");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_EMBEDDING_REQUIRED);
                }
                // 1:1 verification against the employee's own profile only
                result = faceVerificationService.verify(employeeId, faceEmbedding);
                attempt.setLivenessStatus("NOT_RUN");
            }

            attempt.setVerificationMethod("FACE");
            if (result.score() != null && result.score() >= 0 && result.score() <= 1) {
                attempt.setFaceMatchScore(BigDecimal.valueOf(result.score()));
            }
            var verificationStatus = result.status();
            if (verificationStatus == FaceVerificationService.Status.MATCH
                    && (result.score() == null || !Float.isFinite(result.score())
                            || result.score() < policy.getFaceMatchThreshold().floatValue())) {
                verificationStatus = FaceVerificationService.Status.NO_MATCH;
            }
            switch (verificationStatus) {
                case MATCH -> { }
                case NO_MATCH -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_NO_MATCH");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_NO_MATCH);
                }
                case QUALITY_FAILED -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_QUALITY_FAILED");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_QUALITY_FAILED);
                }
                case LIVENESS_FAILED -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("LIVENESS_FAILED");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.LIVENESS_FAILED);
                }
                case MODEL_MISMATCH -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("MODEL_VERSION_MISMATCH");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.MODEL_VERSION_MISMATCH);
                }
                case NOT_IMPLEMENTED -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_VERIFICATION_NOT_IMPLEMENTED");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_NOT_IMPLEMENTED);
                }
                case UNAVAILABLE -> {
                    attempt.setResultStatus("FAILED");
                    attempt.setFailureReason("FACE_SERVICE_UNAVAILABLE");
                    attemptAuditService.recordFailure(attempt);
                    throw new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
                }
            }
        }

        // ============ attendance row ============
        Attendance attendance = attendanceRepository
                .findByEmployeeIdAndShiftIdAndWorkDate(employeeId, shift.getShiftId(), workDate)
                .orElse(null);

        Instant now = Instant.now();
        String failureReason = null;

        if (checkIn) {
            if (attendance != null && attendance.getFirstCheckIn() != null) {
                attempt.setGpsStatus(attempt.getGpsStatus());
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("ALREADY_CHECKED_IN");
                attempt.setAttendanceId(attendance.getAttendanceId());
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.ALREADY_CHECKED_IN);
            }
            if (attendance == null) {
                attendance = Attendance.builder()
                        .attendanceId(UUID.randomUUID())
                        .employeeId(employeeId)
                        .shiftId(shift.getShiftId())
                        .locationId(attempt.getLocationId())
                        .policyId(policy.getPolicyId())
                        .workDate(workDate)
                        .totalWorkMinutes(0)
                        .lateMinutes(0)
                        .earlyLeaveMinutes(0)
                        .status("OPEN")
                        .createdAt(now)
                        .updatedAt(now)
                        .build();
            }
            attendance.setFirstCheckIn(now);
            attendance.setLateMinutes(lateMinutes(shift, now));
            attempt.setAttendanceId(attendance.getAttendanceId());
        } else {
            if (attendance == null || attendance.getFirstCheckIn() == null) {
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("NO_CHECK_IN_YET");
                attempt.setAttendanceId(attendance == null ? null : attendance.getAttendanceId());
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.NO_CHECK_IN_YET);
            }
            if (attendance.getLastCheckOut() != null) {
                attempt.setAttendanceId(attendance.getAttendanceId());
                attempt.setResultStatus("FAILED");
                attempt.setFailureReason("ALREADY_CHECKED_OUT");
                attemptAuditService.recordFailure(attempt);
                throw new AppException(ErrorCode.ALREADY_CHECKED_OUT);
            }
            attendance.setLastCheckOut(now);
            attendance.setEarlyLeaveMinutes(earlyLeaveMinutes(shift, now));
            attendance.setTotalWorkMinutes(totalWorkMinutes(attendance));
            attendance.setStatus("COMPLETED");
            attempt.setAttendanceId(attendance.getAttendanceId());
        }

        attendance.setUpdatedAt(now);
        attendance = attendanceRepository.save(attendance);

        // persist attempt FIRST so attendance_events.attempt_id FK is satisfied
        attempt.setResultStatus("SUCCESS");
        attempt = attemptRepository.save(attempt);

        // event â€” UNIQUE(attempt_id) guards idempotency
        if (eventRepository.existsByAttemptId(attempt.getAttemptId())) {
            return toResponse(attempt, attendance, now);
        }
        AttendanceEvent event = AttendanceEvent.builder()
                .eventId(UUID.randomUUID())
                .attendanceId(attendance.getAttendanceId())
                .attemptId(attempt.getAttemptId())
                .eventType(checkIn ? "CHECK_IN" : "CHECK_OUT")
                .eventTime(now)
                .createdAt(now)
                .build();
        eventRepository.save(event);

        return toResponse(attempt, attendance, now);
    }

    public List<CheckinAttempt> myAttempts(UUID employeeId, int limit) {
        return attemptRepository.findByEmployeeIdOrderByAttemptedAtDesc(employeeId)
                .stream().limit(limit).toList();
    }

    public List<Attendance> myHistory(UUID employeeId, LocalDate from, LocalDate to) {
        if (to.isBefore(from))
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);
        return attendanceRepository.findByEmployeeAndRange(employeeId, from, to);
    }

    public Attendance getAttendance(UUID employeeId, String attendanceId) {
        Attendance a = attendanceRepository.findById(UUID.fromString(attendanceId))
                .orElseThrow(() -> new AppException(ErrorCode.ATTENDANCE_NOT_FOUND));
        if (!a.getEmployeeId().equals(employeeId))
            throw new AppException(ErrorCode.FORBIDDEN);
        return a;
    }

    public org.springframework.data.domain.Page<ManageAttendanceItemResponse> manageAttendance(
            UUID actorId,
            LocalDate from,
            LocalDate to,
            String departmentId,
            String status,
            String filter,
            String keyword,
            int page,
            int size) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDate effectiveFrom = from != null ? from : today.withDayOfMonth(1);
        LocalDate effectiveTo = to != null ? to : today;
        if (effectiveTo.isBefore(effectiveFrom))
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);

        boolean orgWide = isOrgWideActor(actorId);
        UUID scopedDeptId = null;
        if (orgWide) {
            if (departmentId != null && !departmentId.isBlank()) {
                scopedDeptId = UUID.fromString(departmentId);
            }
        } else {
            var actor = employeeRepository.findById(actorId)
                    .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
            if (actor.getDepartmentId() == null) {
                return org.springframework.data.domain.Page.empty(
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200)));
            }
            scopedDeptId = actor.getDepartmentId();
        }
        return attendanceManageRepository.search(
                effectiveFrom, effectiveTo, scopedDeptId, status, filter, keyword, page, size);
    }

    private boolean isOrgWideActor(UUID actorId) {
        return employeeRoleRepository.findByEmployeeId(actorId).stream()
                .map(er -> roleRepository.findById(er.getRoleId()))
                .flatMap(Optional::stream)
                .anyMatch(r -> "ADMIN".equals(r.getRoleCode()) || "HR".equals(r.getRoleCode()));
    }

    // ============ helpers ============

    /**
     * Overnight shifts: work_date is the shift start date. If the employee
     * punches after midnight (still inside yesterday's shift), the work date
     * is the previous day.
     */
    private LocalDate resolveWorkDate(LocalDate today, WorkShift shift) {
        if (!shift.getIsOvernight())
            return today;
        LocalTime now = LocalTime.now(BUSINESS_ZONE);
        // after midnight and before shift end â†’ belong to yesterday's shift
        if (now.isBefore(shift.getEndTime()))
            return today.minusDays(1);
        return today;
    }

    private int lateMinutes(WorkShift shift, Instant punchTime) {
        LocalTime punch = LocalDateTime.ofInstant(punchTime, BUSINESS_ZONE).toLocalTime();
        long grace = shift.getLateGraceMinutes();
        long diff = Duration.between(shift.getStartTime(), punch).toMinutes();
        return diff > grace ? (int) (diff - grace) : 0;
    }

    private int earlyLeaveMinutes(WorkShift shift, Instant punchTime) {
        LocalTime punch = LocalDateTime.ofInstant(punchTime, BUSINESS_ZONE).toLocalTime();
        long grace = shift.getEarlyLeaveGraceMinutes();
        long diff = Duration.between(punch, shift.getEndTime()).toMinutes();
        return diff > grace ? (int) (diff - grace) : 0;
    }

    private int totalWorkMinutes(Attendance a) {
        if (a.getFirstCheckIn() == null || a.getLastCheckOut() == null)
            return 0;
        return (int) Duration.between(a.getFirstCheckIn(), a.getLastCheckOut()).toMinutes();
    }

    private record GeofenceDistance(AttendancePolicyLocationRepository.Geofence location, double meters) {
        boolean outside() {
            return meters > location.getAllowedRadiusMeters();
        }
    }

    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                        * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * R * Math.asin(Math.sqrt(Math.min(1, a)));
    }

    private PunchResponse toResponse(CheckinAttempt attempt, Attendance attendance, Instant now) {
        return PunchResponse.builder()
                .attemptId(attempt.getAttemptId().toString())
                .attendanceId(attendance == null ? null : attendance.getAttendanceId().toString())
                .punchType(attempt.getPunchType())
                .workDate(attendance == null ? null : attendance.getWorkDate())
                .gpsStatus(attempt.getGpsStatus())
                .distanceFromLocationMeters(attempt.getDistanceFromLocationMeters())
                .resultStatus(attempt.getResultStatus())
                .failureReason(attempt.getFailureReason())
                .eventTime(now)
                .firstCheckIn(attendance == null ? null : attendance.getFirstCheckIn())
                .lastCheckOut(attendance == null ? null : attendance.getLastCheckOut())
                .lateMinutes(attendance == null ? null : attendance.getLateMinutes())
                .earlyLeaveMinutes(attendance == null ? null : attendance.getEarlyLeaveMinutes())
                .build();
    }
}
