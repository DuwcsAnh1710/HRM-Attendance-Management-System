package com.example.hrms.features.rbac;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {
    Optional<Permission> findByPermissionCode(String permissionCode);

    List<Permission> findByPermissionCodeIn(Collection<String> permissionCodes);

    @Query("""
            select count(p) > 0 from Permission p
            join RolePermission rp on rp.permissionId = p.permissionId
            join Role r on r.roleId = rp.roleId
            join EmployeeRole er on er.roleId = r.roleId
            where er.employeeId = :employeeId and p.permissionCode = :permission and r.roleCode in :roles
            """)
    boolean hasPermissionThroughRoles(@Param("employeeId") UUID employeeId,
            @Param("permission") String permission, @Param("roles") Collection<String> roles);

    /**
     * Distinct permission codes of all roles assigned to an employee (RBAC
     * authority source). DISTINCT is applied in Java to keep JPQL portable.
     */
    @Query("""
            select p.permissionCode from Permission p
            join RolePermission rp on rp.permissionId = p.permissionId
            join EmployeeRole er on er.roleId = rp.roleId
            where er.employeeId = :employeeId
            """)
    List<String> findPermissionCodesByEmployeeId(@Param("employeeId") UUID employeeId);
}
