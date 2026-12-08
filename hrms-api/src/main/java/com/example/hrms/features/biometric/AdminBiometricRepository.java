package com.example.hrms.features.biometric;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse.Detail;
import com.example.hrms.features.biometric.dto.EmployeeBiometricResponse.Profile;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AdminBiometricRepository {

    private static final String METADATA = """
            SELECT e.employee_id, e.employee_code, e.full_name, e.status AS employee_status,
                   c.consent_status, c.recorded_at, p.profile_id, p.status AS profile_status,
                   p.model_version, p.enrolled_at, p.expires_at, p.revoked_at
            FROM employees e
            LEFT JOIN LATERAL (
                SELECT consent_status, recorded_at
                FROM biometric_consents
                WHERE employee_id = e.employee_id
                ORDER BY recorded_at DESC, consent_id DESC
                LIMIT 1
            ) c ON TRUE
            LEFT JOIN LATERAL (
                SELECT profile_id, status, model_version, enrolled_at, expires_at, revoked_at
                FROM employee_biometric_profiles
                WHERE employee_id = e.employee_id
                ORDER BY (status = 'ACTIVE') DESC, enrolled_at DESC, profile_id DESC
                LIMIT 1
            ) p ON TRUE
            """;

    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<EmployeeBiometricResponse> list(Pageable pageable) {
        var items = jdbc.query(METADATA + " ORDER BY e.full_name, e.employee_id LIMIT ? OFFSET ?",
                (rs, row) -> employee(rs), pageable.getPageSize(), pageable.getOffset());
        var count = jdbc.queryForObject("SELECT COUNT(*) FROM employees", Long.class);
        return new PageImpl<>(items, pageable, count);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail get(UUID employeeId) {
        var employee = jdbc.query(METADATA + " WHERE e.employee_id = ?", (rs, row) -> employee(rs), employeeId)
                .stream().findFirst().orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        var profiles = jdbc.query("""
                SELECT profile_id, status AS profile_status, model_version, enrolled_at, expires_at, revoked_at
                FROM employee_biometric_profiles
                WHERE employee_id = ?
                ORDER BY enrolled_at DESC, profile_id DESC
                """, (rs, row) -> profile(rs), employeeId);
        return new Detail(employee, profiles);
    }

    private EmployeeBiometricResponse employee(ResultSet row) throws SQLException {
        var consent = row.getString("consent_status");
        return new EmployeeBiometricResponse(row.getObject("employee_id", UUID.class), row.getString("employee_code"),
                row.getString("full_name"), row.getString("employee_status"), consent == null ? "NONE" : consent,
                instant(row, "recorded_at"), profile(row));
    }

    private Profile profile(ResultSet row) throws SQLException {
        var id = row.getObject("profile_id", UUID.class);
        return id == null ? null : new Profile(id, row.getString("profile_status"), row.getString("model_version"),
                instant(row, "enrolled_at"), instant(row, "expires_at"), instant(row, "revoked_at"));
    }

    private Instant instant(ResultSet row, String name) throws SQLException {
        Timestamp value = row.getTimestamp(name);
        return value == null ? null : value.toInstant();
    }
}
