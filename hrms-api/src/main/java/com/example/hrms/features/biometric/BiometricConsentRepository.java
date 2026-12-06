package com.example.hrms.features.biometric;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BiometricConsentRepository extends JpaRepository<BiometricConsent, UUID> {
    List<BiometricConsent> findByEmployeeIdOrderByRecordedAtDesc(UUID employeeId);
}
