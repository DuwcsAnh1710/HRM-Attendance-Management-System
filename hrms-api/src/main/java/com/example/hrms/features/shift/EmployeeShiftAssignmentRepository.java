package com.example.hrms.features.shift;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface EmployeeShiftAssignmentRepository extends JpaRepository<EmployeeShiftAssignment, UUID> {

  @Query("""
      select a from EmployeeShiftAssignment a
      where a.employeeId = :employeeId
        and a.effectiveFrom <= :to
        and (a.effectiveTo is null or a.effectiveTo >= :from)
      """)
  List<EmployeeShiftAssignment> findActiveByEmployee(@Param("employeeId") UUID employeeId,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);

  List<EmployeeShiftAssignment> findByEmployeeIdOrderByEffectiveFromDesc(UUID employeeId);

  long countByShiftId(UUID shiftId);

  // overlap check used by the service to prevent conflicting assignments
  @Query("""
      select a from EmployeeShiftAssignment a
      where a.employeeId = :employeeId
        and a.effectiveFrom <= :effectiveTo
        and (a.effectiveTo is null or a.effectiveTo >= :effectiveFrom)
      """)
  List<EmployeeShiftAssignment> findOverlapping(@Param("employeeId") UUID employeeId,
      @Param("effectiveFrom") LocalDate effectiveFrom,
      @Param("effectiveTo") LocalDate effectiveTo);
}
