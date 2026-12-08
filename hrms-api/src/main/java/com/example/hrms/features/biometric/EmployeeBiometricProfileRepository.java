package com.example.hrms.features.biometric;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeBiometricProfileRepository extends JpaRepository<EmployeeBiometricProfile, UUID> {
    // backed by partial UNIQUE(employee_id) WHERE status='ACTIVE'
    Optional<EmployeeBiometricProfile> findByEmployeeIdAndStatus(UUID employeeId, String status);

    List<EmployeeBiometricProfile> findByEmployeeIdAndStatusIn(UUID employeeId, List<String> statuses);

    default Optional<EmployeeBiometricProfile> findActiveProfile(UUID employeeId) {
        return findByEmployeeIdAndStatus(employeeId, "ACTIVE");
    }
}
