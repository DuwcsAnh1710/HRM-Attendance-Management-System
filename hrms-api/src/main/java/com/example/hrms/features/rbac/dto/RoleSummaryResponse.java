package com.example.hrms.features.rbac.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RoleSummaryResponse {
    String roleId;
    String roleCode;
    String roleName;
    String description;
    List<String> permissions;
}
