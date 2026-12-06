package com.example.hrms.features.shift;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WorkShiftRepository extends JpaRepository<WorkShift, UUID> {
    Optional<WorkShift> findByShiftCode(String shiftCode);

    @org.springframework.data.jpa.repository.Query("select s from WorkShift s where s.shiftId = :id and s.status = :status")
    Optional<WorkShift> findActiveById(@org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("status") String status);

    Page<WorkShift> findByShiftNameContainingIgnoreCase(String keyword, Pageable pageable);
}
