package com.example.hrms.features.location;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface AttendancePolicyRepository extends JpaRepository<AttendancePolicy, UUID> {
    Optional<AttendancePolicy> findByPolicyCode(String policyCode);

    // Both policy and location writes take this lock before checking cross-table invariants.
    @Modifying
    @Query(value = "LOCK TABLE attendance_policies IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockConfiguration();

    @Query("""
            select count(p) > 0 from AttendancePolicy p
            where p.status = 'ACTIVE' and p.policyId <> :id
              and p.effectiveFrom <= coalesce(:ends, p.effectiveFrom)
              and (p.effectiveTo is null or p.effectiveTo >= :starts)
            """)
    boolean hasOverlappingActivePolicy(@Param("id") UUID id, @Param("starts") LocalDate starts,
            @Param("ends") LocalDate ends);

    @Query("""
            select p from AttendancePolicy p
            where p.status = 'ACTIVE'
              and p.effectiveFrom <= :date
              and (p.effectiveTo is null or p.effectiveTo >= :date)
            """)
    Optional<AttendancePolicy> findActiveByDate(@Param("date") LocalDate date);
}
