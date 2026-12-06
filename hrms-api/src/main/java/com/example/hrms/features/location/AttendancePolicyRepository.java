package com.example.hrms.features.location;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface AttendancePolicyRepository extends JpaRepository<AttendancePolicy, UUID> {
    Optional<AttendancePolicy> findByPolicyCode(String policyCode);

    @Query("""
            select p from AttendancePolicy p
            where p.status = 'ACTIVE'
              and p.effectiveFrom <= :date
              and (p.effectiveTo is null or p.effectiveTo >= :date)
            """)
    Optional<AttendancePolicy> findActiveByDate(@Param("date") LocalDate date);
}
