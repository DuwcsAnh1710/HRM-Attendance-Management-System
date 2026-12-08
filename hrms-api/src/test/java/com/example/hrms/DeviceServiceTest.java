package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.features.audit.AdminAuditLogService;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.biometric.RegisteredDevice;
import com.example.hrms.features.biometric.RegisteredDeviceRepository;
import com.example.hrms.features.device.DeviceService;
import com.example.hrms.features.device.DeviceStatus;
import com.example.hrms.features.rbac.PermissionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

class DeviceServiceTest {

    private final RegisteredDeviceRepository repository = mock(RegisteredDeviceRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final DeviceService service = new DeviceService(repository, permissions, mock(AdminAuditLogService.class));

    @Test
    void employeeCannotFilterAnotherOwnersDevices() {
        var actor = new TestingAuthenticationToken(UUID.randomUUID().toString(), null, "ROLE_EMPLOYEE", "DEVICE_READ");

        assertThatExceptionOfType(AppException.class)
                .isThrownBy(() -> service.list(UUID.randomUUID(), DeviceStatus.ACTIVE, PageRequest.of(0, 10), actor))
                .satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verifyNoInteractions(repository);
    }

    @Test
    void revokedDeviceCannotBeUnlockedByAnAdministrator() {
        var admin = UUID.randomUUID();
        var id = UUID.randomUUID();
        var actor = new TestingAuthenticationToken(admin.toString(), null, "ROLE_ADMIN", "DEVICE_WRITE");
        var revoked = new RegisteredDevice();
        revoked.setStatus("REVOKED");
        when(permissions.hasPermissionThroughRoles(admin, "DEVICE_WRITE", Set.of("ADMIN", "HR"))).thenReturn(true);
        when(repository.findByIdForUpdate(id, null)).thenReturn(Optional.of(revoked));

        assertThatExceptionOfType(AppException.class).isThrownBy(() -> service.updateStatus(id, "ACTIVE", actor))
                .satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.DEVICE_ALREADY_REVOKED));
        assertThat(revoked.getStatus()).isEqualTo("REVOKED");
        verify(repository).findByIdForUpdate(id, null);
        verifyNoMoreInteractions(repository);
    }
}
