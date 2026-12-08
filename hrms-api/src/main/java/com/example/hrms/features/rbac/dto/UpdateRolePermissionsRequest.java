package com.example.hrms.features.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record UpdateRolePermissionsRequest(
        List<@NotNull UUID> permissionIds,
        List<@NotBlank @Size(max = 100) String> permissionCodes) {
}
