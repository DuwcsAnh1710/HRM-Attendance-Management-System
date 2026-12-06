package com.example.hrms.features.hr;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {
    Optional<Employee> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCode(String employeeCode);

    @Query("select e.status from Employee e where e.employeeId = :id")
    Optional<String> findStatusById(@Param("id") UUID id);

    Page<Employee> findByFullNameContainingIgnoreCaseOrEmailContainingIgnoreCase(String keyword, String keyword2, Pageable pageable);

    Page<Employee> findByDepartmentId(UUID departmentId, Pageable pageable);

    Page<Employee> findByStatus(String status, Pageable pageable);
}
