package com.example.hrms.features.leave;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, UUID> {
  List<LeaveRequest> findByEmployeeIdOrderByCreatedAtDesc(UUID employeeId);

  Page<LeaveRequest> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

  // overlapping approved/pending requests for the same employee
  @Query("""
      select r from LeaveRequest r
      where r.employeeId = :employeeId
        and r.status in ('PENDING','APPROVED')
        and r.startDate <= :endDate and r.endDate >= :startDate
      """)
  List<LeaveRequest> findOverlapping(@Param("employeeId") UUID employeeId,
      @Param("startDate") LocalDate startDate,
      @Param("endDate") LocalDate endDate);
}
