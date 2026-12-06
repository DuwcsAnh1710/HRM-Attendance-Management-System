package com.example.hrms.features.leave;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LeaveBalanceTransactionRepository extends JpaRepository<LeaveBalanceTransaction, UUID> {
    List<LeaveBalanceTransaction> findByBalanceIdOrderByCreatedAtDesc(UUID balanceId);

    List<LeaveBalanceTransaction> findByBalanceIdInOrderByCreatedAtDesc(Collection<UUID> balanceIds);
}
