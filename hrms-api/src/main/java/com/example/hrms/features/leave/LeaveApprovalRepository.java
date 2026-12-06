package com.example.hrms.features.leave;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LeaveApprovalRepository extends JpaRepository<LeaveApproval, UUID> {
    List<LeaveApproval> findByRequestIdOrderByApprovalLevelAsc(UUID requestId);

    List<LeaveApproval> findByApproverIdOrderByDecidedAtDesc(UUID approverId);
}
