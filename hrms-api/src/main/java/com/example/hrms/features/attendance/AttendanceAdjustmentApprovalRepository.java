package com.example.hrms.features.attendance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttendanceAdjustmentApprovalRepository extends JpaRepository<AttendanceAdjustmentApproval, UUID> {
    List<AttendanceAdjustmentApproval> findByAdjustmentIdOrderByApprovalLevelAsc(UUID adjustmentId);
}
