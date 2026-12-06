package com.example.hrms.features.rbac;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EmployeeRoleRepository extends JpaRepository<EmployeeRole, UUID> {
    List<EmployeeRole> findByEmployeeId(UUID employeeId);

    List<EmployeeRole> findByRoleId(UUID roleId);
}
