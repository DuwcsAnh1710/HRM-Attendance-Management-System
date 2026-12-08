package com.example.hrms.features.device;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.device.dto.DeviceResponse;
import com.example.hrms.features.device.dto.UpdateDeviceStatusRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService service;

    @GetMapping
    @PreAuthorize("hasAuthority('DEVICE_READ')")
    public ApiResponse<Page<DeviceResponse>> list(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) DeviceStatus status,
            @PageableDefault(size = 20, sort = "registeredAt", direction = Sort.Direction.DESC) Pageable pageable,
            Authentication actor) {
        return ApiResponse.<Page<DeviceResponse>>builder()
                .result(service.list(employeeId, status, pageable, actor)).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('DEVICE_READ')")
    public ApiResponse<DeviceResponse> get(@PathVariable UUID id, Authentication actor) {
        return ApiResponse.<DeviceResponse>builder().result(service.get(id, actor)).build();
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('DEVICE_WRITE')")
    public ApiResponse<DeviceResponse> updateStatus(@PathVariable UUID id,
            @Valid @RequestBody UpdateDeviceStatusRequest request, Authentication actor) {
        return ApiResponse.<DeviceResponse>builder().result(service.updateStatus(id, request.status(), actor)).build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('DEVICE_WRITE')")
    public ApiResponse<DeviceResponse> revoke(@PathVariable UUID id, Authentication actor) {
        return ApiResponse.<DeviceResponse>builder().result(service.revoke(id, actor)).build();
    }
}
