package com.example.hrms.features.hr.dto;

import com.example.hrms.features.hr.validation.CccdNumber;
import jakarta.validation.constraints.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeCreationRequest {
    String departmentId;
    String positionId;

    @NotBlank
    @Size(max = 30)
    String employeeCode;

    @NotBlank
    @Size(max = 150)
    String fullName;

    @NotBlank
    @Email
    @Size(max = 150)
    String email;

    @NotBlank
    @Size(min = 8, max = 100, message = "PASSWORD_INVALID")
    String password;

    @Size(max = 30)
    String phone;

    @CccdNumber
    String cccdNumber;

    LocalDate dateOfBirth;

    @Size(max = 20)
    String gender;

    @Size(max = 5000)
    String address;

    @Size(max = 500)
    String avatarUrl;

    @NotNull
    LocalDate hireDate;
}
