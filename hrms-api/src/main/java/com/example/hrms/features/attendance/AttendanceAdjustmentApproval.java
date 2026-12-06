package com.example.hrms.features.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "attendance_adjustment_approvals")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceAdjustmentApproval {
    @Id
    @Column(name = "approval_id")
    private UUID approvalId;

    @Column(name = "adjustment_id", nullable = false)
    private UUID adjustmentId;

    @Column(name = "approver_id", nullable = false)
    private UUID approverId;

    @Column(name = "approval_level", nullable = false)
    private Integer approvalLevel;

    @Column(nullable = false, length = 20)
    private String decision;

    @Column(columnDefinition = "text")
    private String comments;

    @Column(name = "decided_at")
    private Instant decidedAt;
}
