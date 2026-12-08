package com.example.hrms.features.hr.dto;

import com.example.hrms.features.hr.validation.CccdNumber;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeUpdateRequest {
    String departmentId;
    String positionId;

    @Size(max = 150)
    String fullName;

    @Email
    @Size(max = 150)
    String email;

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

    LocalDate terminationDate;
}
