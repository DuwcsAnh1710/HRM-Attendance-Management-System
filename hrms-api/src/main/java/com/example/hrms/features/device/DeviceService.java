package com.example.hrms.features.device;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.features.audit.AdminAuditLogService;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.biometric.RegisteredDevice;
import com.example.hrms.features.biometric.RegisteredDeviceRepository;
import com.example.hrms.features.device.dto.DeviceResponse;
import com.example.hrms.features.rbac.PermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "deviceId", "employeeId", "deviceName", "deviceType", "status", "registeredAt", "lastUsedAt");
    private static final Set<String> ORGANIZATION_ROLES = Set.of("ADMIN", "HR");

    private final RegisteredDeviceRepository devices;
    private final PermissionRepository permissions;
    private final AdminAuditLogService audit;

    @Transactional(readOnly = true)
    public Page<DeviceResponse> list(UUID employeeId, DeviceStatus status, Pageable pageable, Authentication actor) {
        UUID owner = ownerScope(actor, "DEVICE_READ");
        if (owner != null && employeeId != null && !owner.equals(employeeId)) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        Sort sort = pageable.getSort();
        if (sort.stream().anyMatch(order -> !SORTABLE_FIELDS.contains(order.getProperty()))) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        if (sort.getOrderFor("deviceId") == null) {
            sort = sort.and(Sort.by("deviceId"));
        }
        var page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
        return devices.findSummaries(owner == null ? employeeId : owner, status == null ? null : status.name(), page);
    }

    @Transactional(readOnly = true)
    public DeviceResponse get(UUID id, Authentication actor) {
        return summary(id, ownerScope(actor, "DEVICE_READ"));
    }

    @Transactional
    public DeviceResponse updateStatus(UUID id, String status, Authentication actor) {
        if (!DeviceStatus.ACTIVE.name().equals(status) && !DeviceStatus.LOCKED.name().equals(status)) {
            throw new AppException(ErrorCode.INVALID_DEVICE_STATUS);
        }
        UUID owner = ownerScope(actor, "DEVICE_WRITE");
        // Self-service DEVICE_WRITE allows revocation. Only management can toggle a lock.
        if (owner != null) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        RegisteredDevice device = lock(id, null);
        if (DeviceStatus.REVOKED.name().equals(device.getStatus())) {
            throw new AppException(ErrorCode.DEVICE_ALREADY_REVOKED);
        }
        if (!status.equals(device.getStatus())) {
            device.setStatus(status);
            audit.record(DeviceStatus.LOCKED.name().equals(status) ? "DEVICE_LOCKED" : "DEVICE_UNLOCKED",
                    "REGISTERED_DEVICE", id, "Device lock status changed", Map.of("status", status));
        }
        return summary(id, null);
    }

    @Transactional
    public DeviceResponse revoke(UUID id, Authentication actor) {
        UUID owner = ownerScope(actor, "DEVICE_WRITE");
        RegisteredDevice device = lock(id, owner);
        if (!DeviceStatus.REVOKED.name().equals(device.getStatus())) {
            device.setStatus(DeviceStatus.REVOKED.name());
            if (owner == null) {
                audit.record("DEVICE_REVOKED", "REGISTERED_DEVICE", id, "Device revoked by management", Map.of());
            }
        }
        return summary(id, owner);
    }

    private RegisteredDevice lock(UUID id, UUID owner) {
        return devices.findByIdForUpdate(id, owner)
                .orElseThrow(() -> new AppException(ErrorCode.DEVICE_NOT_FOUND));
    }

    private DeviceResponse summary(UUID id, UUID owner) {
        return devices.findSummary(id, owner).orElseThrow(() -> new AppException(ErrorCode.DEVICE_NOT_FOUND));
    }

    private UUID ownerScope(Authentication actor, String permission) {
        UUID employeeId = UUID.fromString(actor.getName());
        boolean organizationRole = actor.getAuthorities().stream().anyMatch(authority ->
                "ROLE_ADMIN".equals(authority.getAuthority()) || "ROLE_HR".equals(authority.getAuthority()));
        // A self-service grant from EMPLOYEE does not inherit the scope of another role.
        if (organizationRole && permissions.hasPermissionThroughRoles(employeeId, permission, ORGANIZATION_ROLES)) {
            return null;
        }
        return employeeId;
    }
}
