package com.example.hrms.features.attendance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CheckinAttemptRepository extends JpaRepository<CheckinAttempt, UUID> {
    List<CheckinAttempt> findByEmployeeIdOrderByAttemptedAtDesc(UUID employeeId);

    Optional<CheckinAttempt> findByClientRequestId(String clientRequestId);
}
