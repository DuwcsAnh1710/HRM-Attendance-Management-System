package com.example.hrms.features.biometric;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "registered_devices")
@Getter
@Setter
@NoArgsConstructor
public class RegisteredDevice {
    @Id
    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "device_name", length = 150)
    private String deviceName;

    @Column(name = "device_type", nullable = false, length = 30)
    private String deviceType;

    @Column(name = "device_fingerprint_hash", length = 255)
    private String deviceFingerprintHash;

    @Column(name = "browser_name", length = 100)
    private String browserName;

    @Column(name = "operating_system", length = 100)
    private String operatingSystem;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;
}
