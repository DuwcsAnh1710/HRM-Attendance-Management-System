package com.example.hrms.features.leave;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, UUID> {
    Optional<LeaveBalance> findByEmployeeIdAndLeaveTypeIdAndBalanceYear(UUID employeeId, UUID leaveTypeId,
            Integer balanceYear);

    List<LeaveBalance> findByEmployeeIdAndBalanceYear(UUID employeeId, Integer balanceYear);
}
