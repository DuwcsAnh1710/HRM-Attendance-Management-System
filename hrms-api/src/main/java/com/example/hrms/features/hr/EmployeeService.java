package com.example.hrms.features.hr;

import com.example.hrms.features.audit.AdminAuditLogService;
import com.example.hrms.features.auth.RefreshTokenService;
import java.util.Map;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.config.SecurityCacheService;
import com.example.hrms.features.hr.dto.EmployeeCreationRequest;
import com.example.hrms.features.hr.dto.EmployeeResponse;
import com.example.hrms.features.hr.dto.EmployeeUpdateRequest;
import com.example.hrms.features.hr.dto.NfcIdentityUpdateRequest;
import com.example.hrms.features.hr.validation.CccdNumberValidator;
import com.example.hrms.features.rbac.EmployeeRole;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.RoleRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmployeeService {

    private static final String NFC_CCCD = "NFC_CCCD";
    private static final ZoneId CCCD_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> SORTABLE_FIELDS = Set.of("employeeId", "employeeCode", "fullName", "email",
            "departmentId", "positionId", "status", "hireDate", "terminationDate", "createdAt", "updatedAt");

    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    PositionRepository positionRepository;
    PasswordEncoder passwordEncoder;
    SecurityCacheService securityCacheService;
    RefreshTokenService refreshTokens;
    AdminAuditLogService audit;
    RoleRepository roleRepository;
    EmployeeRoleRepository employeeRoleRepository;

    @Transactional
    public EmployeeResponse create(EmployeeCreationRequest request) {
        if (employeeRepository.existsByEmailIgnoreCase(request.getEmail()))
            throw new AppException(ErrorCode.EMPLOYEE_EXISTED);
        if (employeeRepository.existsByEmployeeCode(request.getEmployeeCode()))
            throw new AppException(ErrorCode.EMPLOYEE_EXISTED);
        UUID employeeId = UUID.randomUUID();
        String cccdNumber = CccdNumberValidator.normalize(request.getCccdNumber());
        ensureCccdAvailable(cccdNumber, employeeId);
        Employee e = Employee.builder()
                .employeeId(employeeId)
                .departmentId(parse(request.getDepartmentId()))
                .positionId(parse(request.getPositionId()))
                .employeeCode(request.getEmployeeCode())
                .fullName(request.getFullName())
                .email(request.getEmail().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .cccdNumber(cccdNumber)
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .address(request.getAddress())
                .avatarUrl(request.getAvatarUrl())
                .hireDate(request.getHireDate())
                .status("ACTIVE")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        Employee saved = employeeRepository.saveAndFlush(e);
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
        Employee e = employeeRepository.findByIdForUpdate(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        String previousStatus = e.getStatus();
        String cccdNumber = CccdNumberValidator.normalize(request.getCccdNumber());
        boolean identityChanged = changed(cccdNumber, e.getCccdNumber())
                || changed(request.getFullName(), e.getFullName())
                || changed(request.getDateOfBirth(), e.getDateOfBirth())
                || changed(request.getGender(), e.getGender());
        if (cccdNumber != null) {
            ensureCccdAvailable(cccdNumber, e.getEmployeeId());
        }
        if (e.isIdentityVerified() && identityChanged) {
            e.setIdentityVerified(false);
            e.setIdentityVerifiedAt(null);
            e.setIdentityVerificationMethod(null);
        }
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
        if (cccdNumber != null)
            e.setCccdNumber(cccdNumber);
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
        Employee saved = employeeRepository.saveAndFlush(e);
        if (identityChanged) {
            audit.record("EMPLOYEE_IDENTITY_UPDATED", "EMPLOYEE", saved.getEmployeeId(),
                    "Employee identity updated by management", Map.of());
        }
        statusChanged(saved, previousStatus);
        return toResponse(saved);
    }

    @Transactional
    public EmployeeResponse updateIdentityFromNfc(UUID employeeId, NfcIdentityUpdateRequest request) {
        if (request.cccdExpiryDate().isBefore(LocalDate.now(CCCD_ZONE))) {
            throw new AppException(ErrorCode.CCCD_EXPIRED);
        }
        String gender = switch (foldVietnamese(request.gender())) {
            case "m", "male", "nam" -> "Nam";
            case "f", "female", "nu" -> "Nữ";
            case "x", "other", "khac", "<" -> "Khác";
            default -> throw new AppException(ErrorCode.INVALID_CCCD_GENDER);
        };
        Employee e = employeeRepository.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (!"ACTIVE".equals(e.getStatus())) {
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        }
        ensureCccdAvailable(request.cccdNumber(), employeeId);
        String currentNumber = CccdNumberValidator.normalize(e.getCccdNumber());
        if (changed(currentNumber, request.cccdNumber())
                || changed(e.getDateOfBirth(), request.dateOfBirth())
                || (e.getFullName() != null && !e.getFullName().isBlank()
                        && !foldVietnamese(e.getFullName()).equals(foldVietnamese(request.fullName())))) {
            throw new AppException(ErrorCode.CCCD_PROFILE_MISMATCH);
        }

        // Optional chip fields may be unavailable on a rescan. Preserve the values already on file.
        String nationality = request.nationality() == null ? e.getNationality() : request.nationality();
        String origin = request.placeOfOrigin() == null ? e.getPlaceOfOrigin() : request.placeOfOrigin();
        String permanentAddress = request.permanentAddress() == null ? e.getPermanentAddress() : request.permanentAddress();
        LocalDate issueDate = request.cccdIssueDate() == null ? e.getCccdIssueDate() : request.cccdIssueDate();
        String address = e.getAddress();
        if ((address == null || address.isBlank()) && permanentAddress != null) {
            address = permanentAddress;
        }
        if (e.isIdentityVerified() && NFC_CCCD.equals(e.getIdentityVerificationMethod())
                && e.getIdentityVerifiedAt() != null
                && request.cccdNumber().equals(e.getCccdNumber()) && request.fullName().equals(e.getFullName())
                && request.dateOfBirth().equals(e.getDateOfBirth()) && gender.equals(e.getGender())
                && request.cccdExpiryDate().equals(e.getCccdExpiryDate())
                && Objects.equals(nationality, e.getNationality()) && Objects.equals(origin, e.getPlaceOfOrigin())
                && Objects.equals(permanentAddress, e.getPermanentAddress())
                && Objects.equals(issueDate, e.getCccdIssueDate()) && Objects.equals(address, e.getAddress())) {
            return toResponse(e);
        }

        e.setCccdNumber(request.cccdNumber());
        e.setFullName(request.fullName());
        e.setDateOfBirth(request.dateOfBirth());
        e.setGender(gender);
        e.setNationality(nationality);
        e.setPlaceOfOrigin(origin);
        e.setPermanentAddress(permanentAddress);
        e.setCccdIssueDate(issueDate);
        e.setCccdExpiryDate(request.cccdExpiryDate());
        e.setAddress(address);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        e.setIdentityVerified(true);
        e.setIdentityVerifiedAt(now);
        e.setIdentityVerificationMethod(NFC_CCCD);
        e.setUpdatedAt(now);
        return toResponse(employeeRepository.saveAndFlush(e));
    }

    private void ensureCccdAvailable(String cccdNumber, UUID employeeId) {
        if (cccdNumber != null && employeeRepository.isCccdAssignedToAnotherEmployee(cccdNumber, employeeId)) {
            throw new AppException(ErrorCode.CCCD_NUMBER_IN_USE);
        }
    }

    private boolean changed(Object supplied, Object current) {
        return supplied != null && !supplied.equals(current);
    }

    private String foldVietnamese(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replace('đ', 'd')
                .replaceAll("(?U)\\s+", " ").strip();
    }

    public EmployeeResponse get(String id) {
        return toResponse(employeeRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND)));
    }

    public Page<EmployeeResponse> search(String keyword, String departmentId, String status, Pageable pageable) {
        if (pageable.getSort().stream().anyMatch(order -> !SORTABLE_FIELDS.contains(order.getProperty()))) {
            throw new AppException(ErrorCode.INVALID_EMPLOYEE_SORT);
        }
        UUID department;
        try {
            department = parse(departmentId);
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.INVALID_DEPARTMENT_ID);
        }
        String pattern = keyword == null || keyword.isBlank() ? null : "%"
                + keyword.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        Specification<Employee> filters = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (department != null) {
                predicates.add(cb.equal(root.get("departmentId"), department));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (pattern != null) {
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("employeeCode")), pattern, '!'),
                        cb.like(cb.lower(root.get("fullName")), pattern, '!'),
                        cb.like(cb.lower(root.get("email")), pattern, '!')));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return employeeRepository.findAll(filters, pageable).map(this::toResponse);
    }

    @Transactional
    public EmployeeResponse updateStatus(String id, String status) {
        Employee e = employeeRepository.findByIdForUpdate(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (!java.util.List.of("ACTIVE", "INACTIVE", "ON_LEAVE", "TERMINATED").contains(status))
            throw new AppException(ErrorCode.INVALID_EMPLOYEE_STATUS);
        String previousStatus = e.getStatus();
        e.setStatus(status);
        e.setUpdatedAt(Instant.now());
        Employee saved = employeeRepository.save(e);
        statusChanged(saved, previousStatus);
        return toResponse(saved);
    }

    private void statusChanged(Employee employee, String previousStatus) {
        if (previousStatus.equals(employee.getStatus())) return;
        UUID id = employee.getEmployeeId();
        if (!"ACTIVE".equals(employee.getStatus())) {
            refreshTokens.revokeAll(id);
        }
        securityCacheService.evictEmployeeState(id);
        audit.record("EMPLOYEE_STATUS_CHANGED", "EMPLOYEE", id, "Employee status changed",
                Map.of("previousStatus", previousStatus, "status", employee.getStatus()));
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
                .cccdNumber(e.getCccdNumber())
                .nationality(e.getNationality())
                .placeOfOrigin(e.getPlaceOfOrigin())
                .permanentAddress(e.getPermanentAddress())
                .cccdIssueDate(e.getCccdIssueDate())
                .cccdExpiryDate(e.getCccdExpiryDate())
                .identityVerified(e.isIdentityVerified())
                .identityVerifiedAt(e.getIdentityVerifiedAt())
                .identityVerificationMethod(e.getIdentityVerificationMethod())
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
