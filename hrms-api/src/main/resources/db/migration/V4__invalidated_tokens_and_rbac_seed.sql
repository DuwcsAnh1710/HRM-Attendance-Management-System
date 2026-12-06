-- =====================================================================
-- HRMS 3.0 — V4: token invalidation table + RBAC seed + initial admin
-- Admin credentials come from environment variables (no hardcoding):
--   HRMS_ADMIN_EMAIL, HRMS_ADMIN_PASSWORD_HASH (BCrypt, cost 10)
-- =====================================================================
CREATE TABLE IF NOT EXISTS invalidated_tokens (
    id VARCHAR(64) PRIMARY KEY,
    expiry_time TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_invalidated_tokens_expiry ON invalidated_tokens (expiry_time);

-- RBAC seed: only insert when the tables are empty (idempotent)
INSERT INTO
    roles (
        role_id,
        role_code,
        role_name,
        description,
        created_at
    )
SELECT gen_random_uuid (), r.role_code, r.role_name, r.description, NOW()
FROM (
        VALUES (
                'ADMIN', 'Administrator', 'Full system administration'
            ), (
                'HR', 'HR Officer', 'Human resources management'
            ), (
                'MANAGER', 'Manager', 'Team management'
            ), (
                'EMPLOYEE', 'Employee', 'Base employee role'
            )
    ) AS r (
        role_code, role_name, description
    )
WHERE
    NOT EXISTS (
        SELECT 1
        FROM roles
        WHERE
            role_code = r.role_code
    );

INSERT INTO
    permissions (
        permission_id,
        permission_code,
        permission_name,
        description
    )
SELECT gen_random_uuid (), p.permission_code, p.permission_name, p.permission_code
FROM (
        VALUES (
                'DEPARTMENT_READ', 'Read departments'
            ), (
                'DEPARTMENT_WRITE', 'Create/update/delete departments'
            ), (
                'POSITION_READ', 'Read positions'
            ), (
                'POSITION_WRITE', 'Create/update/delete positions'
            ), (
                'EMPLOYEE_READ', 'Read employee profiles'
            ), (
                'EMPLOYEE_WRITE', 'Create/update/delete employees'
            ), (
                'SHIFT_READ', 'Read shifts and assignments'
            ), (
                'SHIFT_WRITE', 'Manage shifts and assignments'
            ), (
                'LOCATION_READ', 'Read work locations'
            ), (
                'LOCATION_WRITE', 'Manage work locations'
            ), (
                'POLICY_READ', 'Read attendance policies'
            ), (
                'POLICY_WRITE', 'Manage attendance policies'
            ), (
                'DEVICE_READ', 'Read registered devices'
            ), (
                'DEVICE_WRITE', 'Register/revoke devices'
            ), (
                'BIOMETRIC_READ', 'Read biometric enrollment status (no embedding data)'
            ), (
                'BIOMETRIC_WRITE', 'Enroll/revoke biometric profiles'
            ), (
                'ATTENDANCE_READ', 'Read attendance records'
            ), (
                'ATTENDANCE_CHECKIN', 'Perform check-in/check-out'
            ), (
                'ATTENDANCE_ADJUST', 'Request attendance adjustment'
            ), (
                'ATTENDANCE_ADJUST_APPROVE', 'Approve/reject attendance adjustments'
            ), (
                'LEAVE_READ', 'Read leave requests and balances'
            ), (
                'LEAVE_REQUEST', 'Submit leave requests'
            ), (
                'LEAVE_APPROVE', 'Approve/reject leave requests'
            ), (
                'LEAVE_BALANCE_MANAGE', 'Manage leave allocations and balances'
            ), (
                'REPORT_VIEW', 'View dashboards and reports'
            ), (
                'RBAC_MANAGE', 'Manage roles, permissions and assignments'
            )
    ) AS p (
        permission_code, permission_name
    )
WHERE
    NOT EXISTS (
        SELECT 1
        FROM permissions
        WHERE
            permission_code = p.permission_code
    );

-- Full matrix for ADMIN; HR/MANAGER/EMPLOYEE subsets
INSERT INTO
    role_permissions (role_id, permission_id)
SELECT ro.role_id, pe.permission_id
FROM roles ro, permissions pe
WHERE
    ro.role_code = 'ADMIN'
    AND NOT EXISTS (
        SELECT 1
        FROM role_permissions rp
        WHERE
            rp.role_id = ro.role_id
            AND rp.permission_id = pe.permission_id
    );

INSERT INTO
    role_permissions (role_id, permission_id)
SELECT ro.role_id, pe.permission_id
FROM roles ro
    JOIN permissions pe ON pe.permission_code IN (
        'DEPARTMENT_READ', 'POSITION_READ', 'EMPLOYEE_READ', 'SHIFT_READ', 'LOCATION_READ', 'POLICY_READ', 'DEVICE_READ', 'BIOMETRIC_READ', 'ATTENDANCE_READ', 'LEAVE_READ', 'REPORT_VIEW', 'EMPLOYEE_WRITE'
    )
WHERE
    ro.role_code = 'HR'
    AND NOT EXISTS (
        SELECT 1
        FROM role_permissions rp
        WHERE
            rp.role_id = ro.role_id
            AND rp.permission_id = pe.permission_id
    );

INSERT INTO
    role_permissions (role_id, permission_id)
SELECT ro.role_id, pe.permission_id
FROM roles ro
    JOIN permissions pe ON pe.permission_code IN (
        'EMPLOYEE_READ', 'SHIFT_READ', 'ATTENDANCE_READ', 'LEAVE_READ', 'LEAVE_APPROVE', 'ATTENDANCE_ADJUST_APPROVE', 'REPORT_VIEW'
    )
WHERE
    ro.role_code = 'MANAGER'
    AND NOT EXISTS (
        SELECT 1
        FROM role_permissions rp
        WHERE
            rp.role_id = ro.role_id
            AND rp.permission_id = pe.permission_id
    );

INSERT INTO
    role_permissions (role_id, permission_id)
SELECT ro.role_id, pe.permission_id
FROM roles ro
    JOIN permissions pe ON pe.permission_code IN (
        'ATTENDANCE_CHECKIN', 'ATTENDANCE_ADJUST', 'LEAVE_REQUEST', 'BIOMETRIC_WRITE', 'BIOMETRIC_READ', 'DEVICE_WRITE', 'LEAVE_READ', 'ATTENDANCE_READ'
    )
WHERE
    ro.role_code = 'EMPLOYEE'
    AND NOT EXISTS (
        SELECT 1
        FROM role_permissions rp
        WHERE
            rp.role_id = ro.role_id
            AND rp.permission_id = pe.permission_id
    );

-- Initial admin employee from env-provided values via Flyway placeholders
-- (admin_email / admin_password_hash), only if provided
INSERT INTO
    employees (
        employee_id,
        employee_code,
        full_name,
        email,
        password_hash,
        hire_date,
        status,
        created_at,
        updated_at
    )
SELECT
    gen_random_uuid (),
    'EMP_ADMIN',
    'System Administrator',
    LOWER('${admin_email}'),
    '${admin_password_hash}',
    CURRENT_DATE,
    'ACTIVE',
    NOW(),
    NOW()
WHERE
    '${admin_email}' <> ''
    AND NOT EXISTS (
        SELECT 1
        FROM employees
        WHERE
            lower(email) = LOWER('${admin_email}')
    );

-- Grant ADMIN role to the seeded admin
INSERT INTO
    employee_roles (
        employee_id,
        role_id,
        assigned_at
    )
SELECT e.employee_id, r.role_id, NOW()
FROM employees e, roles r
WHERE
    LOWER(e.email) = LOWER('${admin_email}')
    AND r.role_code = 'ADMIN'
    AND '${admin_email}' <> ''
    AND NOT EXISTS (
        SELECT 1
        FROM employee_roles er
        WHERE
            er.employee_id = e.employee_id
            AND er.role_id = r.role_id
    );