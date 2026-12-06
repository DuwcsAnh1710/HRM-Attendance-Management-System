package com.example.hrms.features.shift;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.shift.dto.ShiftAssignmentRequest;
import com.example.hrms.features.shift.dto.ShiftAssignmentResponse;
import com.example.hrms.features.shift.dto.WorkShiftRequest;
import com.example.hrms.features.shift.dto.WorkShiftResponse;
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
public class ShiftController {

    ShiftService shiftService;

    // ---------------- work shifts ----------------

    @PostMapping("/shifts")
    @PreAuthorize("hasAuthority('SHIFT_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<WorkShiftResponse> createShift(@Valid @RequestBody WorkShiftRequest request) {
        return ApiResponse.<WorkShiftResponse>builder()
                .result(shiftService.createShift(request)).build();
    }

    @GetMapping("/shifts")
    @PreAuthorize("hasAuthority('SHIFT_READ')")
    public ApiResponse<Page<WorkShiftResponse>> searchShifts(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<WorkShiftResponse>>builder()
                .result(shiftService.searchShifts(keyword, page, size)).build();
    }

    @GetMapping("/shifts/{id}")
    @PreAuthorize("hasAuthority('SHIFT_READ')")
    public ApiResponse<WorkShiftResponse> getShift(@PathVariable String id) {
        return ApiResponse.<WorkShiftResponse>builder()
                .result(shiftService.getShift(id)).build();
    }

    @PutMapping("/shifts/{id}")
    @PreAuthorize("hasAuthority('SHIFT_WRITE')")
    public ApiResponse<WorkShiftResponse> updateShift(@PathVariable String id,
            @Valid @RequestBody WorkShiftRequest request) {
        return ApiResponse.<WorkShiftResponse>builder()
                .result(shiftService.updateShift(id, request)).build();
    }

    @DeleteMapping("/shifts/{id}")
    @PreAuthorize("hasAuthority('SHIFT_WRITE')")
    public ApiResponse<Void> deleteShift(@PathVariable String id) {
        shiftService.deleteShift(id);
        return ApiResponse.<Void>builder().build();
    }

    // ---------------- assignments ----------------

    @PostMapping("/shift-assignments")
    @PreAuthorize("hasAuthority('SHIFT_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ShiftAssignmentResponse> assign(@Valid @RequestBody ShiftAssignmentRequest request) {
        UUID assignedBy = UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
        return ApiResponse.<ShiftAssignmentResponse>builder()
                .result(shiftService.assign(request, assignedBy)).build();
    }

    @GetMapping("/shift-assignments")
    @PreAuthorize("hasAuthority('SHIFT_READ')")
    public ApiResponse<List<ShiftAssignmentResponse>> getEmployeeAssignments(@RequestParam String employeeId) {
        return ApiResponse.<List<ShiftAssignmentResponse>>builder()
                .result(shiftService.getEmployeeAssignments(employeeId)).build();
    }

    @DeleteMapping("/shift-assignments/{id}")
    @PreAuthorize("hasAuthority('SHIFT_WRITE')")
    public ApiResponse<Void> unassign(@PathVariable String id) {
        shiftService.unassign(id);
        return ApiResponse.<Void>builder().build();
    }

    @GetMapping("/shift-schedule")
    @PreAuthorize("hasAuthority('SHIFT_READ')")
    public ApiResponse<List<ShiftService.ScheduleEntry>> getSchedule(
            @RequestParam String employeeId,
            @RequestParam String from,
            @RequestParam String to) {
        return ApiResponse.<List<ShiftService.ScheduleEntry>>builder()
                .result(shiftService.getSchedule(employeeId,
                        LocalDate.parse(from), LocalDate.parse(to)))
                .build();
    }
}
