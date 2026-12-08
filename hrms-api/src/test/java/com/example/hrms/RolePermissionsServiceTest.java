package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.features.audit.AdminAuditLogService;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.hr.DepartmentRepository;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.hr.PositionRepository;
import com.example.hrms.features.rbac.Permission;
import com.example.hrms.features.rbac.PermissionRepository;
import com.example.hrms.features.rbac.RbacService;
import com.example.hrms.features.rbac.Role;
import com.example.hrms.features.rbac.RolePermissionRepository;
import com.example.hrms.features.rbac.RoleRepository;
import com.example.hrms.features.rbac.dto.UpdateRolePermissionsRequest;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

class RolePermissionsServiceTest {

    private final RoleRepository roles = mock(RoleRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final RolePermissionRepository grants = mock(RolePermissionRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final RbacService service = new RbacService(roles, permissions, grants, mock(EmployeeRepository.class),
            mock(DepartmentRepository.class), mock(PositionRepository.class), jdbc, mock(AdminAuditLogService.class));

    @Test
    void adminCannotRemoveTheManagementPermission() {
        var id = role("ADMIN");
        var request = new UpdateRolePermissionsRequest(null, List.of());

        assertThatExceptionOfType(AppException.class).isThrownBy(() -> service.updatePermissions(id, request))
                .satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ADMIN_RBAC_REQUIRED));
        verifyNoInteractions(grants, jdbc);
    }

    @Test
    void unknownPermissionPreventsAnyChanges() {
        var id = role("TEST_ROLE");
        var known = new Permission();
        known.setPermissionId(UUID.randomUUID());
        var missing = UUID.randomUUID();
        when(permissions.findAllById(Set.of(known.getPermissionId(), missing))).thenReturn(List.of(known));
        var request = new UpdateRolePermissionsRequest(List.of(known.getPermissionId(), missing), null);

        assertThatExceptionOfType(AppException.class).isThrownBy(() -> service.updatePermissions(id, request))
                .satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PERMISSION_NOT_FOUND));
        verifyNoInteractions(grants, jdbc);
    }

    private UUID role(String code) {
        var role = new Role();
        role.setRoleId(UUID.randomUUID());
        role.setRoleCode(code);
        when(roles.findByIdForUpdate(role.getRoleId())).thenReturn(Optional.of(role));
        return role.getRoleId();
    }
}
