package com.example.hrms.features.hr.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DepartmentRequest {
    @NotBlank
    @Size(max = 30)
    String departmentCode;

    @NotBlank
    @Size(max = 150)
    String departmentName;

    @Size(max = 5000)
    String description;
}
