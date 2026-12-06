package com.example.hrms.features.biometric;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RegisteredDeviceRepository extends JpaRepository<RegisteredDevice, UUID> {
    List<RegisteredDevice> findByEmployeeIdAndStatus(UUID employeeId, String status);
}
