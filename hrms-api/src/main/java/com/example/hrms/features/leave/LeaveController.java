package com.example.hrms.features.leave;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.leave.dto.BalanceResponse;
import com.example.hrms.features.leave.dto.DecisionDto;
import com.example.hrms.features.leave.dto.LeaveRequestDto;
import com.example.hrms.features.leave.dto.LeaveRequestResponse;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LeaveController {

    LeaveService leaveService;
    LeaveTypeQueryService leaveTypeService;

    private UUID me() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @PostMapping("/leave-requests")
    @PreAuthorize("hasAuthority('LEAVE_REQUEST')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LeaveRequestResponse> submit(@Valid @RequestBody LeaveRequestDto request) {
        return ApiResponse.<LeaveRequestResponse>builder()
                .result(leaveService.submit(me(), request)).build();
    }

    @GetMapping("/leave-requests/my")
    @PreAuthorize("hasAuthority('LEAVE_READ')")
    public ApiResponse<List<LeaveRequestResponse>> myRequests() {
        return ApiResponse.<List<LeaveRequestResponse>>builder()
                .result(leaveService.myRequests(me())).build();
    }

    @PostMapping("/leave-requests/{id}/cancel")
    @PreAuthorize("hasAuthority('LEAVE_REQUEST')")
    public ApiResponse<LeaveRequestResponse> cancel(@PathVariable String id) {
        return ApiResponse.<LeaveRequestResponse>builder()
                .result(leaveService.cancel(me(), id)).build();
    }

    @PostMapping("/leave-requests/{id}/decision")
    @PreAuthorize("hasAuthority('LEAVE_APPROVE')")
    public ApiResponse<LeaveRequestResponse> decide(@PathVariable String id,
            @Valid @RequestBody DecisionDto decision) {
        return ApiResponse.<LeaveRequestResponse>builder()
                .result(leaveService.decide(me(), id, decision)).build();
    }

    @GetMapping("/leave-requests/pending")
    @PreAuthorize("hasAuthority('LEAVE_APPROVE')")
    public ApiResponse<Page<LeaveRequestResponse>> pending(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<LeaveRequestResponse>>builder()
                .result(leaveService.pending(page, size)).build();
    }

    @GetMapping("/leave-requests/manage")
    @PreAuthorize("hasAuthority('LEAVE_APPROVE')")
    public ApiResponse<Page<LeaveRequestResponse>> manage(
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<LeaveRequestResponse>>builder()
                .result(leaveService.manage(me(), status, keyword, page, size)).build();
    }

    @GetMapping("/leave-balances")
    @PreAuthorize("hasAuthority('LEAVE_READ')")
    public ApiResponse<BalanceResponse> myBalances(
            @RequestParam(defaultValue = "#{T(java.time.LocalDate).now().year}") int year) {
        return ApiResponse.<BalanceResponse>builder()
                .result(leaveService.myBalances(me(), year)).build();
    }

    @GetMapping("/leave-balances/ledger")
    @PreAuthorize("hasAuthority('LEAVE_READ')")
    public ApiResponse<List<LeaveBalanceTransaction>> myLedger(
            @RequestParam(defaultValue = "#{T(java.time.LocalDate).now().year}") int year) {
        return ApiResponse.<List<LeaveBalanceTransaction>>builder()
                .result(leaveService.myLedger(me(), year)).build();
    }

    /** HR sets quota for an employee's year (create or adjust; ledger-tracked). */
    @PostMapping("/leave-balances/allocate")
    @PreAuthorize("hasAuthority('LEAVE_BALANCE_MANAGE')")
    public ApiResponse<BalanceResponse.Entry> allocate(@RequestParam String employeeId,
            @RequestParam String leaveTypeId,
            @RequestParam int year,
            @RequestParam java.math.BigDecimal days) {
        return ApiResponse.<BalanceResponse.Entry>builder()
                .result(leaveService.allocate(UUID.fromString(employeeId), leaveTypeId, year, days, me()))
                .build();
    }

    @GetMapping("/leave-types")
    @PreAuthorize("hasAuthority('LEAVE_READ')")
    public ApiResponse<List<LeaveType>> types() {
        return ApiResponse.<List<LeaveType>>builder()
                .result(leaveTypeService.all()).build();
    }
}
