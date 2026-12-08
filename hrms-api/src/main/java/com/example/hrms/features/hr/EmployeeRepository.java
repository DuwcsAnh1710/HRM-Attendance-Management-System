package com.example.hrms.features.hr;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {
    Optional<Employee> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where lower(e.email) = lower(:email)")
    Optional<Employee> findByEmailForUpdate(@Param("email") String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCode(String employeeCode);

    @Query("""
            select count(e) > 0 from Employee e
            where trim(e.cccdNumber) = :number and e.employeeId <> :employeeId
            """)
    boolean isCccdAssignedToAnotherEmployee(@Param("number") String number, @Param("employeeId") UUID employeeId);

    @Query("select e.status from Employee e where e.employeeId = :id")
    Optional<String> findStatusById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.employeeId = :id")
    Optional<Employee> findByIdForUpdate(@Param("id") UUID id);
}
