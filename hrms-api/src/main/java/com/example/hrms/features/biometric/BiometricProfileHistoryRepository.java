package com.example.hrms.features.biometric;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BiometricProfileHistoryRepository extends JpaRepository<BiometricProfileHistory, UUID> {
    List<BiometricProfileHistory> findByProfileIdOrderByPerformedAtDesc(UUID profileId);
}
