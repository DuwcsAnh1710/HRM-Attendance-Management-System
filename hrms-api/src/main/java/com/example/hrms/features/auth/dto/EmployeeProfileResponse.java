package com.example.hrms.features.auth.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeProfileResponse {
    String employeeId;
    String employeeCode;
    String fullName;
    String email;
    String phone;
    String cccdNumber;
    String nationality;
    String placeOfOrigin;
    String permanentAddress;
    LocalDate cccdIssueDate;
    LocalDate cccdExpiryDate;
    boolean identityVerified;
    Instant identityVerifiedAt;
    String identityVerificationMethod;
    String departmentId;
    String departmentName;
    String positionId;
    String positionName;
    LocalDate dateOfBirth;
    String gender;
    String address;
    LocalDate hireDate;
    String avatarUrl;
    String status;
    List<String> roles;
    List<String> permissions;
}
