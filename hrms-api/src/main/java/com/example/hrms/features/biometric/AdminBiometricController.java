package com.example.hrms.features.biometric;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse.Change;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse.Detail;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/admin/biometric/employees")
@RequiredArgsConstructor
public class AdminBiometricController {

    private final AdminBiometricRepository queries;
    private final BiometricService biometricService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('BIOMETRIC_READ')")
    public ApiResponse<Page<EmployeeBiometricResponse>> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size)),
                Sort.by("fullName", "employeeId"));
        return ApiResponse.<Page<EmployeeBiometricResponse>>builder().result(queries.list(pageable)).build();
    }

    @GetMapping("/{employeeId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('BIOMETRIC_READ')")
    public ApiResponse<Detail> get(@PathVariable UUID employeeId) {
        return ApiResponse.<Detail>builder().result(queries.get(employeeId)).build();
    }

    @PostMapping("/{employeeId}/revoke")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('BIOMETRIC_WRITE')")
    public ApiResponse<Change> revoke(@PathVariable UUID employeeId, @RequestParam(required = false) String reason,
            Principal principal) {
        var description = reason == null || reason.isBlank() ? "administrator request" : reason.strip();
        int count = biometricService.revokeEmployeeProfile(employeeId, UUID.fromString(principal.getName()), description);
        return ApiResponse.<Change>builder().result(new Change(employeeId, count)).build();
    }

    @DeleteMapping("/{employeeId}/purge")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('BIOMETRIC_WRITE')")
    public ApiResponse<Change> purge(@PathVariable UUID employeeId, Principal principal) {
        int count = biometricService.purgeEmployeeProfiles(employeeId, UUID.fromString(principal.getName()));
        return ApiResponse.<Change>builder().result(new Change(employeeId, count)).build();
    }
}
