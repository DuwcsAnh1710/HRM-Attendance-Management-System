package com.example.hrms.features.hr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "departments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Department {
    @Id
    @Column(name = "department_id")
    UUID departmentId;

    @Column(name = "department_code", nullable = false, length = 30)
    String departmentCode;

    @Column(name = "department_name", nullable = false, length = 150)
    String departmentName;

    @Column(columnDefinition = "text")
    String description;

    @Column(nullable = false, length = 20)
    String status;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;
}
