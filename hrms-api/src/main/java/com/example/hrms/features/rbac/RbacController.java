package com.example.hrms.features.rbac;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.rbac.dto.AccountRoleResponse;
import com.example.hrms.features.rbac.dto.RoleSummaryResponse;
import com.example.hrms.features.rbac.dto.UpdateEmployeeRolesRequest;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/rbac")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RbacController {

    RbacService rbacService;

    private UUID me() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('RBAC_MANAGE')")
    public ApiResponse<List<RoleSummaryResponse>> listRoles() {
        return ApiResponse.<List<RoleSummaryResponse>>builder()
                .result(rbacService.listRoles())
                .build();
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('RBAC_MANAGE')")
    public ApiResponse<Page<AccountRoleResponse>> listAccounts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.<Page<AccountRoleResponse>>builder()
                .result(rbacService.listAccounts(keyword, roleCode, status, page, size))
                .build();
    }

    @PutMapping("/employees/{id}/roles")
    @PreAuthorize("hasAuthority('RBAC_MANAGE')")
    public ApiResponse<AccountRoleResponse> updateRoles(
            @PathVariable String id,
            @Valid @RequestBody UpdateEmployeeRolesRequest request) {
        return ApiResponse.<AccountRoleResponse>builder()
                .result(rbacService.updateEmployeeRoles(me(), id, request.getRoles()))
                .build();
    }
}
