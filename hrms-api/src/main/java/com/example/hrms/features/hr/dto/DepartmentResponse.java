package com.example.hrms.features.hr.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DepartmentResponse {
    String departmentId;
    String departmentCode;
    String departmentName;
    String description;
    String managerId;
    String managerName;
    String status;
    Long activeEmployeeCount;
    Instant createdAt;
    Instant updatedAt;
}
