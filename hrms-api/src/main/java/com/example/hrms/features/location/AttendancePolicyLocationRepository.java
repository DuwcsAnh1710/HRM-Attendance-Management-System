package com.example.hrms.features.location;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttendancePolicyLocationRepository extends JpaRepository<AttendancePolicyLocation, UUID> {
    List<AttendancePolicyLocation> findByPolicyIdAndLocationId(UUID policyId, UUID locationId);

    List<AttendancePolicyLocation> findByPolicyId(UUID policyId);

    List<AttendancePolicyLocation> findByLocationId(UUID locationId);
}
