package com.example.hrms.features.shift;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "employee_shift_assignments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeShiftAssignment {
    @Id
    @Column(name = "assignment_id")
    UUID assignmentId;

    @Column(name = "employee_id", nullable = false)
    UUID employeeId;

    @Column(name = "shift_id", nullable = false)
    UUID shiftId;

    @Column(name = "effective_from", nullable = false)
    LocalDate effectiveFrom;

    @Column(name = "effective_to")
    LocalDate effectiveTo;

    @Column(name = "assigned_by")
    UUID assignedBy;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;
}
