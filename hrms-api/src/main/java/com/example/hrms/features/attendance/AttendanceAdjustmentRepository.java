package com.example.hrms.features.attendance;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceAdjustmentRepository extends JpaRepository<AttendanceAdjustment, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AttendanceAdjustment a where a.adjustmentId = :id")
    Optional<AttendanceAdjustment> findByIdForUpdate(@Param("id") UUID id);

    List<AttendanceAdjustment> findByEmployeeIdOrderByCreatedAtDesc(UUID employeeId);

    Page<AttendanceAdjustment> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
}
