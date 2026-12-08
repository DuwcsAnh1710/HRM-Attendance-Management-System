package com.example.hrms.features.rbac;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {
    Optional<Role> findByRoleCode(String roleCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Role r where r.roleId = :id")
    Optional<Role> findByIdForUpdate(@Param("id") UUID id);
}
