package com.example.hrms.features.rbac;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.rbac.dto.RoleSummaryResponse;
import com.example.hrms.features.rbac.dto.UpdateRolePermissionsRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/roles")
@RequiredArgsConstructor
public class RolePermissionController {

    private final RbacService service;

    @PutMapping("/{roleId}/permissions")
    @PreAuthorize("hasAuthority('RBAC_MANAGE')")
    public ApiResponse<RoleSummaryResponse> updatePermissions(@PathVariable UUID roleId,
            @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ApiResponse.<RoleSummaryResponse>builder().result(service.updatePermissions(roleId, request)).build();
    }
}
