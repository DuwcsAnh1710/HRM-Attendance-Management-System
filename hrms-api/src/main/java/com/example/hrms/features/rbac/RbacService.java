package com.example.hrms.features.rbac;

import com.example.hrms.features.audit.AdminAuditLogService;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.config.SecurityCacheService;
import com.example.hrms.features.hr.DepartmentRepository;
import com.example.hrms.features.hr.Employee;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.hr.PositionRepository;
import com.example.hrms.features.rbac.dto.AccountRoleResponse;
import com.example.hrms.features.rbac.dto.RoleSummaryResponse;
import com.example.hrms.features.rbac.dto.UpdateRolePermissionsRequest;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RbacService {

    RoleRepository roleRepository;
    PermissionRepository permissionRepository;
    RolePermissionRepository rolePermissionRepository;
    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    PositionRepository positionRepository;
    JdbcTemplate jdbcTemplate;
    AdminAuditLogService audit;

    // Optional setter-style injection keeps the existing constructor contract stable.
    @NonFinal
    @Autowired(required = false)
    SecurityCacheService securityCacheService;

    public List<RoleSummaryResponse> listRoles() {
        List<Role> roles = roleRepository.findAll().stream()
                .sorted(Comparator.comparing(Role::getRoleCode))
                .toList();

        Map<UUID, List<String>> permsByRole = new HashMap<>();
        jdbcTemplate.query("""
                SELECT rp.role_id::text, p.permission_code
                FROM role_permissions rp
                JOIN permissions p ON p.permission_id = rp.permission_id
                ORDER BY p.permission_code ASC
                """, rs -> {
            UUID roleId = UUID.fromString(rs.getString(1));
            permsByRole.computeIfAbsent(roleId, k -> new ArrayList<>()).add(rs.getString(2));
        });

        return roles.stream()
                .map(r -> toRoleSummary(r, permsByRole.getOrDefault(r.getRoleId(), List.of())))
                .toList();
    }

    @Transactional
    public RoleSummaryResponse updatePermissions(UUID roleId, UpdateRolePermissionsRequest request) {
        if ((request.permissionIds() == null) == (request.permissionCodes() == null)) {
            throw new AppException(ErrorCode.INVALID_PERMISSION_SELECTION);
        }
        // Serialize replacements for one role, including a role that currently has no grants.
        Role role = roleRepository.findByIdForUpdate(roleId)
                .orElseThrow(() -> new AppException(ErrorCode.ROLE_NOT_FOUND));
        List<Permission> requested = resolvePermissions(request);
        List<String> codes = requested.stream().map(Permission::getPermissionCode).sorted().toList();
        if ("ADMIN".equals(role.getRoleCode()) && !codes.contains("RBAC_MANAGE")) {
            throw new AppException(ErrorCode.ADMIN_RBAC_REQUIRED);
        }

        Set<UUID> existingIds = rolePermissionRepository.findByRoleId(roleId).stream()
                .map(RolePermission::getPermissionId).collect(Collectors.toSet());
        Set<UUID> requestedIds = requested.stream().map(Permission::getPermissionId).collect(Collectors.toSet());
        var removals = existingIds.stream().filter(id -> !requestedIds.contains(id))
                .map(id -> new Object[] {roleId, id}).toList();
        var additions = requestedIds.stream().filter(id -> !existingIds.contains(id))
                .map(id -> new Object[] {roleId, id}).toList();
        if (!removals.isEmpty()) {
            jdbcTemplate.batchUpdate("DELETE FROM role_permissions WHERE role_id = ? AND permission_id = ?", removals);
        }
        if (!additions.isEmpty()) {
            jdbcTemplate.batchUpdate("INSERT INTO role_permissions (role_id, permission_id) VALUES (?, ?)", additions);
        }
        if (!removals.isEmpty() || !additions.isEmpty()) {
            audit.record("RBAC_PERMISSION_UPDATED", "ROLE", roleId, "Role permissions replaced",
                    java.util.Map.of("roleCode", role.getRoleCode(), "permissionCodes", codes));
        }
        if (securityCacheService != null) {
            securityCacheService.evictAllAuthorities();
        }
        return toRoleSummary(role, codes);
    }

    private List<Permission> resolvePermissions(UpdateRolePermissionsRequest request) {
        List<Permission> resolved;
        int expected;
        if (request.permissionIds() != null) {
            var ids = Set.copyOf(request.permissionIds());
            expected = ids.size();
            resolved = ids.isEmpty() ? List.of() : permissionRepository.findAllById(ids);
        } else {
            var codes = request.permissionCodes().stream()
                    .map(code -> code.strip().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
            expected = codes.size();
            resolved = codes.isEmpty() ? List.of() : permissionRepository.findByPermissionCodeIn(codes);
        }
        if (resolved.size() != expected) {
            throw new AppException(ErrorCode.PERMISSION_NOT_FOUND);
        }
        return resolved;
    }

    private RoleSummaryResponse toRoleSummary(Role role, List<String> codes) {
        return RoleSummaryResponse.builder()
                .roleId(role.getRoleId().toString())
                .roleCode(role.getRoleCode())
                .roleName(role.getRoleName())
                .description(role.getDescription())
                .permissions(codes)
                .build();
    }

    public Page<AccountRoleResponse> listAccounts(String keyword, String roleCode, String status, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(e.full_name) LIKE ? OR LOWER(e.email) LIKE ? OR LOWER(e.employee_code) LIKE ?)");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND e.status = ?");
            params.add(status.trim());
        }
        if (roleCode != null && !roleCode.isBlank()) {
            where.append("""
                     AND EXISTS (
                        SELECT 1 FROM employee_roles er2
                        JOIN roles r2 ON r2.role_id = er2.role_id
                        WHERE er2.employee_id = e.employee_id AND UPPER(r2.role_code) = ?
                    )""");
            params.add(roleCode.trim().toUpperCase());
        }

        String fromSql = """
                FROM employees e
                LEFT JOIN departments d ON d.department_id = e.department_id
                LEFT JOIN positions p ON p.position_id = e.position_id
                """ + where;

        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long totalElements = total == null ? 0L : total;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);
        int offset = safePage * safeSize;

        List<Object> rowParams = new ArrayList<>(params);
        rowParams.add(safeSize);
        rowParams.add(offset);

        String selectSql = """
                SELECT e.employee_id::text,
                       e.employee_code,
                       e.full_name,
                       e.email,
                       e.phone,
                       e.status,
                       e.department_id::text,
                       d.department_name,
                       e.position_id::text,
                       p.position_name,
                       COALESCE((
                           SELECT string_agg(r.role_code, ',' ORDER BY r.role_code)
                           FROM employee_roles er
                           JOIN roles r ON r.role_id = er.role_id
                           WHERE er.employee_id = e.employee_id
                       ), '') AS roles_csv
                """ + fromSql + " ORDER BY e.full_name ASC LIMIT ? OFFSET ?";

        List<AccountRoleResponse> items = jdbcTemplate.query(selectSql, (rs, idx) -> {
            String csv = rs.getString("roles_csv");
            List<String> roles = (csv == null || csv.isBlank())
                    ? List.of()
                    : Arrays.asList(csv.split(","));
            return AccountRoleResponse.builder()
                    .employeeId(rs.getString("employee_id"))
                    .employeeCode(rs.getString("employee_code"))
                    .fullName(rs.getString("full_name"))
                    .email(rs.getString("email"))
                    .phone(rs.getString("phone"))
                    .status(rs.getString("status"))
                    .departmentId(rs.getString("department_id"))
                    .departmentName(rs.getString("department_name"))
                    .positionId(rs.getString("position_id"))
                    .positionName(rs.getString("position_name"))
                    .roles(roles)
                    .build();
        }, rowParams.toArray());

        return new PageImpl<>(items, PageRequest.of(safePage, safeSize), totalElements);
    }

    @Transactional
    public AccountRoleResponse updateEmployeeRoles(UUID actorId, String employeeIdStr, List<String> roleCodes) {
        UUID targetId = UUID.fromString(employeeIdStr);
        Employee emp = employeeRepository.findById(targetId)
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));

        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String code : roleCodes) {
            if (code != null && !code.isBlank()) {
                normalized.add(code.trim().toUpperCase());
            }
        }
        if (normalized.isEmpty()) {
            throw new AppException(ErrorCode.ROLE_NOT_FOUND);
        }

        if (actorId.equals(targetId) && !normalized.contains("ADMIN")) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }

        List<Role> resolvedRoles = new ArrayList<>();
        for (String code : normalized) {
            Role role = roleRepository.findByRoleCode(code)
                    .orElseThrow(() -> new AppException(ErrorCode.ROLE_NOT_FOUND));
            resolvedRoles.add(role);
        }

        jdbcTemplate.update("DELETE FROM employee_roles WHERE employee_id = ?::uuid", targetId.toString());
        for (Role r : resolvedRoles) {
            jdbcTemplate.update(
                    "INSERT INTO employee_roles (employee_id, role_id, assigned_at, assigned_by) VALUES (?::uuid, ?::uuid, now(), ?::uuid)",
                    targetId.toString(), r.getRoleId().toString(), actorId.toString());
        }
        if (securityCacheService != null) {
            securityCacheService.evictEmployeeAuthorities(targetId);
        }
        audit.record("RBAC_ROLE_ASSIGNED", "EMPLOYEE", targetId, "Employee roles replaced",
                java.util.Map.of("roleCodes", normalized));

        String deptName = emp.getDepartmentId() == null ? null
                : departmentRepository.findById(emp.getDepartmentId()).map(d -> d.getDepartmentName()).orElse(null);
        String posName = emp.getPositionId() == null ? null
                : positionRepository.findById(emp.getPositionId()).map(p -> p.getPositionName()).orElse(null);

        List<String> finalRoles = resolvedRoles.stream()
                .map(Role::getRoleCode)
                .sorted()
                .toList();

        return AccountRoleResponse.builder()
                .employeeId(emp.getEmployeeId().toString())
                .employeeCode(emp.getEmployeeCode())
                .fullName(emp.getFullName())
                .email(emp.getEmail())
                .phone(emp.getPhone())
                .status(emp.getStatus())
                .departmentId(emp.getDepartmentId() == null ? null : emp.getDepartmentId().toString())
                .departmentName(deptName)
                .positionId(emp.getPositionId() == null ? null : emp.getPositionId().toString())
                .positionName(posName)
                .roles(finalRoles)
                .build();
    }
}
