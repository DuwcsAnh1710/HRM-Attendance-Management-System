package com.example.hrms.features.shift;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShiftAssignmentDayRepository extends JpaRepository<ShiftAssignmentDay, UUID> {
    List<ShiftAssignmentDay> findByAssignmentId(UUID assignmentId);

    void deleteByAssignmentId(UUID assignmentId);

    boolean existsByAssignmentIdAndDayOfWeek(UUID assignmentId, Short dayOfWeek);
}
