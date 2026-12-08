package com.example.hrms.features.hr;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {
    Optional<Department> findByDepartmentCode(String departmentCode);

    boolean existsByDepartmentName(String departmentName);

    @Override
    @EntityGraph(attributePaths = "manager")
    Page<Department> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "manager")
    Page<Department> findByDepartmentNameContainingIgnoreCase(String keyword, Pageable pageable);
}
