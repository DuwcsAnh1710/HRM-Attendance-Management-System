package com.example.hrms.features.leave;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "leave_approvals")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveApproval {
    @Id
    @Column(name = "approval_id")
    private UUID approvalId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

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
