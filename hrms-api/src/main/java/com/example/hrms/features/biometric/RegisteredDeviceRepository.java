package com.example.hrms.features.biometric;

import com.example.hrms.features.device.dto.DeviceResponse;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RegisteredDeviceRepository extends JpaRepository<RegisteredDevice, UUID> {
    String SUMMARY = """
            select new com.example.hrms.features.device.dto.DeviceResponse(
                d.deviceId, d.employeeId, e.employeeCode, e.fullName, d.deviceName, d.deviceType,
                d.browserName, d.operatingSystem, d.status, d.registeredAt, d.lastUsedAt)
            from RegisteredDevice d join Employee e on e.employeeId = d.employeeId
            """;

    String FILTER = """
            where d.employeeId = coalesce(:employeeId, d.employeeId)
              and d.status = coalesce(:status, d.status)
            """;

    List<RegisteredDevice> findByEmployeeIdAndStatus(UUID employeeId, String status);

    @Query(value = SUMMARY + FILTER, countQuery = "select count(d) from RegisteredDevice d " + FILTER)
    Page<DeviceResponse> findSummaries(@Param("employeeId") UUID employeeId, @Param("status") String status,
            Pageable pageable);

    @Query(SUMMARY + "where d.deviceId = :id and d.employeeId = coalesce(:owner, d.employeeId)")
    Optional<DeviceResponse> findSummary(@Param("id") UUID id, @Param("owner") UUID owner);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from RegisteredDevice d where d.deviceId = :id and d.employeeId = coalesce(:owner, d.employeeId)")
    Optional<RegisteredDevice> findByIdForUpdate(@Param("id") UUID id, @Param("owner") UUID owner);
}
