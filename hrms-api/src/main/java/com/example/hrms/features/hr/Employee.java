package com.example.hrms.features.hr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@DynamicUpdate
@Table(name = "employees")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Employee {
    @Id
    @Column(name = "employee_id")
    UUID employeeId;

    @Column(name = "department_id")
    UUID departmentId;

    @Column(name = "position_id")
    UUID positionId;

    @Column(name = "employee_code", nullable = false, length = 30)
    String employeeCode;

    @Column(name = "full_name", nullable = false, length = 150)
    String fullName;

    @Column(nullable = false, length = 150)
    String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    String passwordHash;

    @Column(length = 30)
    String phone;

    @Column(name = "cccd_number", length = 20)
    String cccdNumber;

    @Column(length = 100)
    String nationality;

    @Column(name = "place_of_origin", length = 255)
    String placeOfOrigin;

    @Column(name = "permanent_address", length = 500)
    String permanentAddress;

    @Column(name = "cccd_issue_date")
    LocalDate cccdIssueDate;

    @Column(name = "cccd_expiry_date")
    LocalDate cccdExpiryDate;

    @Column(name = "identity_verified", nullable = false)
    boolean identityVerified;

    @Column(name = "identity_verified_at")
    Instant identityVerifiedAt;

    @Column(name = "identity_verification_method", length = 30)
    String identityVerificationMethod;

    @Column(name = "date_of_birth")
    LocalDate dateOfBirth;

    @Column(length = 20)
    String gender;

    @Column(columnDefinition = "text")
    String address;

    @Column(name = "avatar_url", length = 500)
    String avatarUrl;

    @Column(name = "hire_date", nullable = false)
    LocalDate hireDate;

    @Column(name = "termination_date")
    LocalDate terminationDate;

    @Column(nullable = false, length = 30)
    String status;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    // set on every password change; tokens issued before this are rejected (V5)
    @Column(name = "password_changed_at")
    Instant passwordChangedAt;
}
