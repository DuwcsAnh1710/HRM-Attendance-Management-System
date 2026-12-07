package com.example.hrms.features.attendance;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.attendance.dto.AdjustmentRequest;
import com.example.hrms.features.attendance.dto.AdjustmentResponse;
import com.example.hrms.features.attendance.dto.ApprovalRequest;
import com.example.hrms.features.attendance.dto.AttendanceStatusResponse;
import com.example.hrms.features.attendance.dto.ManageAttendanceItemResponse;
import com.example.hrms.features.attendance.dto.PunchRequest;
import com.example.hrms.features.attendance.dto.PunchResponse;
import com.example.hrms.features.shift.ShiftService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AttendanceController {

    AttendanceService attendanceService;
    AttendanceAdjustmentService adjustmentService;
    ShiftService shiftService;

    private UUID me() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    /**
     * Current attendance state for the authenticated employee (mobile app home
     * screen).
     */
    @GetMapping("/attendance/status")
    @PreAuthorize("hasAuthority('ATTENDANCE_CHECKIN')")
    public ApiResponse<AttendanceStatusResponse> status() {
        return ApiResponse.<AttendanceStatusResponse>builder()
                .result(attendanceService.status(me())).build();
    }

    @PostMapping("/attendance/check-in")
    @PreAuthorize("hasAuthority('ATTENDANCE_CHECKIN')")
    public ApiResponse<PunchResponse> checkIn(@Valid @RequestBody PunchRequest request) {
        return ApiResponse.<PunchResponse>builder()
                .result(attendanceService.punch(me(), true, request, decodeFace(request))).build();
    }

    @PostMapping("/attendance/check-out")
    @PreAuthorize("hasAuthority('ATTENDANCE_CHECKIN')")
    public ApiResponse<PunchResponse> checkOut(@Valid @RequestBody PunchRequest request) {
        return ApiResponse.<PunchResponse>builder()
                .result(attendanceService.punch(me(), false, request, decodeFace(request))).build();
    }

    /** never logs the embedding; null when absent */
    private float[] decodeFace(PunchRequest request) {
        if (request.getFaceEmbeddingBase64() == null || request.getFaceEmbeddingBase64().isBlank())
            return null;
        try {
            byte[] raw = java.util.Base64.getDecoder().decode(request.getFaceEmbeddingBase64());
            java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(raw);
            float[] v = new float[raw.length / 4];
            for (int i = 0; i < v.length; i++)
                v[i] = buf.getFloat();
            return v;
        } catch (IllegalArgumentException e) {
            return new float[0]; // invalid → treated as missing but policy may require face
        }
    }

    @GetMapping("/attendance/attempts")
    @PreAuthorize("hasAuthority('ATTENDANCE_CHECKIN')")
    public ApiResponse<List<CheckinAttempt>> myAttempts(@RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.<List<CheckinAttempt>>builder()
                .result(attendanceService.myAttempts(me(), limit)).build();
    }

    @GetMapping("/attendance/history")
    @PreAuthorize("hasAuthority('ATTENDANCE_READ')")
    public ApiResponse<List<Attendance>> myHistory(@RequestParam String from, @RequestParam String to) {
        return ApiResponse.<List<Attendance>>builder()
                .result(attendanceService.myHistory(me(), LocalDate.parse(from), LocalDate.parse(to))).build();
    }

    @GetMapping("/attendance/manage")
    @PreAuthorize("hasAnyAuthority('REPORT_VIEW', 'ATTENDANCE_ADJUST_APPROVE')")
    public ApiResponse<Page<ManageAttendanceItemResponse>> manage(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String filter,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<ManageAttendanceItemResponse>>builder()
                .result(attendanceService.manageAttendance(
                        me(), from, to, departmentId, status, filter, keyword, page, size))
                .build();
    }

    @GetMapping("/attendance/{id}")
    @PreAuthorize("hasAuthority('ATTENDANCE_READ')")
    public ApiResponse<Attendance> get(@PathVariable String id) {
        return ApiResponse.<Attendance>builder()
                .result(attendanceService.getAttendance(me(), id)).build();
    }

    /**
     * Own work schedule (no SHIFT_READ required — employees see only themselves).
     */
    @GetMapping("/me/schedule")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ShiftService.ScheduleEntry>> mySchedule(
            @RequestParam String from, @RequestParam String to) {
        return ApiResponse.<List<ShiftService.ScheduleEntry>>builder()
                .result(shiftService.getSchedule(me().toString(), LocalDate.parse(from), LocalDate.parse(to)))
                .build();
    }

    // ---------------- adjustments ----------------

    @PostMapping("/attendance-adjustments")
    @PreAuthorize("hasAuthority('ATTENDANCE_ADJUST')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AdjustmentResponse> requestAdjustment(@Valid @RequestBody AdjustmentRequest request) {
        return ApiResponse.<AdjustmentResponse>builder()
                .result(adjustmentService.request(me(), request)).build();
    }

    @GetMapping("/attendance-adjustments/my")
    @PreAuthorize("hasAuthority('ATTENDANCE_ADJUST')")
    public ApiResponse<List<AdjustmentResponse>> myAdjustments() {
        return ApiResponse.<List<AdjustmentResponse>>builder()
                .result(adjustmentService.myRequests(me())).build();
    }

    @PostMapping("/attendance-adjustments/{id}/decision")
    @PreAuthorize("hasAuthority('ATTENDANCE_ADJUST_APPROVE')")
    public ApiResponse<AdjustmentResponse> decide(@PathVariable String id,
            @Valid @RequestBody ApprovalRequest request) {
        return ApiResponse.<AdjustmentResponse>builder()
                .result(adjustmentService.approve(me(), id, request)).build();
    }

    @GetMapping("/attendance-adjustments/pending")
    @PreAuthorize("hasAuthority('ATTENDANCE_ADJUST_APPROVE')")
    public ApiResponse<Page<AdjustmentResponse>> pending(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<AdjustmentResponse>>builder()
                .result(adjustmentService.pending(page, size)).build();
    }
}
