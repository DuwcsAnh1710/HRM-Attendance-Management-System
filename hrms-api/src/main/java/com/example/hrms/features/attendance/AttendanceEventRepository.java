package com.example.hrms.features.attendance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttendanceEventRepository extends JpaRepository<AttendanceEvent, UUID> {
    List<AttendanceEvent> findByAttendanceIdOrderByEventTimeAsc(UUID attendanceId);

    boolean existsByAttemptId(UUID attemptId);
}
