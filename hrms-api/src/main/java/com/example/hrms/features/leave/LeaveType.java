package com.example.hrms.features.leave;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "leave_types")
@Getter
@Setter
@NoArgsConstructor
public class LeaveType {
    @Id
    @Column(name = "leave_type_id")
    private UUID leaveTypeId;

    @Column(name = "type_code", nullable = false, length = 30)
    private String typeCode;

    @Column(name = "type_name", nullable = false, length = 100)
    private String typeName;

    @Column(name = "is_paid", nullable = false)
    private Boolean isPaid;

    @Column(name = "default_days", precision = 6, scale = 2)
    private BigDecimal defaultDays;

    @Column(name = "requires_approval", nullable = false)
    private Boolean requiresApproval;

    @Column(nullable = false, length = 20)
    private String status;
}
