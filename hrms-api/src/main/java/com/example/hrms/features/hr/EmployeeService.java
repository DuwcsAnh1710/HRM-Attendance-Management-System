package com.example.hrms.features.hr;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.hr.dto.EmployeeCreationRequest;
import com.example.hrms.features.hr.dto.EmployeeResponse;
import com.example.hrms.features.hr.dto.EmployeeUpdateRequest;
import com.example.hrms.features.rbac.EmployeeRole;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmployeeService {

    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    PositionRepository positionRepository;
    PasswordEncoder passwordEncoder;
    RoleRepository roleRepository;
    EmployeeRoleRepository employeeRoleRepository;

    @Transactional
    public EmployeeResponse create(EmployeeCreationRequest request) {
        if (employeeRepository.existsByEmailIgnoreCase(request.getEmail()))
            throw new AppException(ErrorCode.EMPLOYEE_EXISTED);
        if (employeeRepository.existsByEmployeeCode(request.getEmployeeCode()))
            throw new AppException(ErrorCode.EMPLOYEE_EXISTED);
        Employee e = Employee.builder()
                .employeeId(UUID.randomUUID())
                .departmentId(parse(request.getDepartmentId()))
                .positionId(parse(request.getPositionId()))
                .employeeCode(request.getEmployeeCode())
                .fullName(request.getFullName())
                .email(request.getEmail().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .cccdNumber(request.getCccdNumber())
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .address(request.getAddress())
                .avatarUrl(request.getAvatarUrl())
                .hireDate(request.getHireDate())
                .status("ACTIVE")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        Employee saved = employeeRepository.save(e);
        // default role: EMPLOYEE (new hires get base permissions automatically)
        roleRepository.findByRoleCode("EMPLOYEE").ifPresent(role -> employeeRoleRepository.save(EmployeeRole.builder()
                .employeeId(saved.getEmployeeId())
                .roleId(role.getRoleId())
                .assignedAt(Instant.now())
                .build()));
        return toResponse(saved);
    }

    @Transactional
    public EmployeeResponse update(String id, EmployeeUpdateRequest request) {
        Employee e = employeeRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (request.getDepartmentId() != null)
            e.setDepartmentId(parse(request.getDepartmentId()));
        if (request.getPositionId() != null)
            e.setPositionId(parse(request.getPositionId()));
        if (request.getFullName() != null)
            e.setFullName(request.getFullName());
        if (request.getEmail() != null)
            e.setEmail(request.getEmail().toLowerCase());
        if (request.getPhone() != null)
            e.setPhone(request.getPhone());
        if (request.getCccdNumber() != null)
            e.setCccdNumber(request.getCccdNumber());
        if (request.getDateOfBirth() != null)
            e.setDateOfBirth(request.getDateOfBirth());
        if (request.getGender() != null)
            e.setGender(request.getGender());
        if (request.getAddress() != null)
            e.setAddress(request.getAddress());
        if (request.getAvatarUrl() != null)
            e.setAvatarUrl(request.getAvatarUrl());
        if (request.getTerminationDate() != null) {
            if (request.getTerminationDate().isBefore(e.getHireDate()))
                throw new AppException(ErrorCode.INVALID_TERMINATION_DATE);
            e.setTerminationDate(request.getTerminationDate());
            e.setStatus("TERMINATED");
        }
        e.setUpdatedAt(Instant.now());
        return toResponse(employeeRepository.save(e));
    }

    public EmployeeResponse get(String id) {
        return toResponse(employeeRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND)));
    }

    public Page<EmployeeResponse> search(String keyword, String departmentId, String status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("fullName").ascending());
        Page<Employee> result;
        if (departmentId != null && !departmentId.isBlank()) {
            result = employeeRepository.findByDepartmentId(UUID.fromString(departmentId), pageable);
        } else if (status != null && !status.isBlank()) {
            result = employeeRepository.findByStatus(status, pageable);
        } else if (keyword != null && !keyword.isBlank()) {
            result = employeeRepository
                    .findByFullNameContainingIgnoreCaseOrEmailContainingIgnoreCase(keyword, keyword, pageable);
        } else {
            result = employeeRepository.findAll(pageable);
        }
        return result.map(this::toResponse);
    }

    @Transactional
    public EmployeeResponse updateStatus(String id, String status) {
        Employee e = employeeRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (!java.util.List.of("ACTIVE", "INACTIVE", "ON_LEAVE", "TERMINATED").contains(status))
            throw new AppException(ErrorCode.INVALID_EMPLOYEE_STATUS);
        e.setStatus(status);
        e.setUpdatedAt(Instant.now());
        return toResponse(employeeRepository.save(e));
    }

    private UUID parse(String id) {
        return id == null || id.isBlank() ? null : UUID.fromString(id);
    }

    private EmployeeResponse toResponse(Employee e) {
        return EmployeeResponse.builder()
                .employeeId(e.getEmployeeId().toString())
                .departmentId(e.getDepartmentId() == null ? null : e.getDepartmentId().toString())
                .positionId(e.getPositionId() == null ? null : e.getPositionId().toString())
                .employeeCode(e.getEmployeeCode())
                .fullName(e.getFullName())
                .email(e.getEmail())
                .phone(e.getPhone())
                .dateOfBirth(e.getDateOfBirth())
                .gender(e.getGender())
                .address(e.getAddress())
                .avatarUrl(e.getAvatarUrl())
                .hireDate(e.getHireDate())
                .terminationDate(e.getTerminationDate())
                .status(e.getStatus())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
