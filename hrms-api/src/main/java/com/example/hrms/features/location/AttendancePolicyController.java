package com.example.hrms.features.location;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.location.dto.AttendancePolicyRequest;
import com.example.hrms.features.location.dto.AttendancePolicyResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/attendance-policies")
@RequiredArgsConstructor
public class AttendancePolicyController {

    private final AttendancePolicyService service;

    @GetMapping
    @PreAuthorize("hasAuthority('POLICY_READ')")
    public ApiResponse<Page<AttendancePolicyResponse>> list(@PageableDefault(size = 20, sort = "policyCode") Pageable page) {
        return ApiResponse.<Page<AttendancePolicyResponse>>builder().result(service.list(page)).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('POLICY_READ')")
    public ApiResponse<AttendancePolicyResponse> get(@PathVariable UUID id) {
        return ApiResponse.<AttendancePolicyResponse>builder().result(service.get(id)).build();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('POLICY_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AttendancePolicyResponse> create(@Valid @RequestBody AttendancePolicyRequest request) {
        return ApiResponse.<AttendancePolicyResponse>builder().result(service.create(request)).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('POLICY_WRITE')")
    public ApiResponse<AttendancePolicyResponse> update(@PathVariable UUID id,
            @Valid @RequestBody AttendancePolicyRequest request) {
        return ApiResponse.<AttendancePolicyResponse>builder().result(service.update(id, request)).build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('POLICY_WRITE')")
    public ApiResponse<AttendancePolicyResponse> delete(@PathVariable UUID id) {
        return ApiResponse.<AttendancePolicyResponse>builder().result(service.deactivate(id)).build();
    }
}
