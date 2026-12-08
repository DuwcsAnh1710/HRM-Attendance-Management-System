package com.example.hrms.features.hr.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeResponse {
    String employeeId;
    String departmentId;
    String positionId;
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
    LocalDate dateOfBirth;
    String gender;
    String address;
    String avatarUrl;
    LocalDate hireDate;
    LocalDate terminationDate;
    String status;
    Instant createdAt;
    Instant updatedAt;
}
