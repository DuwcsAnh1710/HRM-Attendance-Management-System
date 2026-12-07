package com.example.hrms.features.rbac.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AccountRoleResponse {
    String employeeId;
    String employeeCode;
    String fullName;
    String email;
    String phone;
    String status;
    String departmentId;
    String departmentName;
    String positionId;
    String positionName;
    List<String> roles;
}
