package com.example.hrms.features.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttendanceAdjustmentRepository extends JpaRepository<AttendanceAdjustment, UUID> {
    List<AttendanceAdjustment> findByEmployeeIdOrderByCreatedAtDesc(UUID employeeId);

    Page<AttendanceAdjustment> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
}
