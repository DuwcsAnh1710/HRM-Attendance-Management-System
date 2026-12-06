package com.example.hrms.features.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {
  Optional<Attendance> findByEmployeeIdAndShiftIdAndWorkDate(UUID employeeId, UUID shiftId, LocalDate workDate);

  @Query("""
      select a from Attendance a
      where a.employeeId = :employeeId
        and a.workDate between :from and :to
      order by a.workDate desc
      """)
  List<Attendance> findByEmployeeAndRange(@Param("employeeId") UUID employeeId,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);
}
