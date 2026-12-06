-- RBAC + leave types + HQ location/policy seed for the test DB (idempotent)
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
                'BIOMETRIC_READ', 'Read biometric enrollment status'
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

INSERT INTO
    work_locations (
        location_id,
        location_code,
        location_name,
        address,
        latitude,
        longitude,
        status,
        created_at
    )
SELECT
    gen_random_uuid (),
    'LOC_HQ',
    'Headquarters',
    'Head Office',
    10.7758440::numeric,
    106.7018230::numeric,
    'ACTIVE',
    NOW()
WHERE
    NOT EXISTS (
        SELECT 1
        FROM work_locations
        WHERE
            location_code = 'LOC_HQ'
    );

INSERT INTO
    attendance_policies (
        policy_id,
        policy_code,
        policy_name,
        require_face,
        require_liveness,
        require_gps,
        max_gps_accuracy_meters,
        face_match_threshold,
        effective_from,
        status
    )
SELECT
    gen_random_uuid (),
    'POL_DEFAULT',
    'Default attendance policy',
    FALSE,
    FALSE,
    TRUE,
    100,
    0.80,
    CURRENT_DATE,
    'ACTIVE'
WHERE
    NOT EXISTS (
        SELECT 1
        FROM attendance_policies
        WHERE
            policy_code = 'POL_DEFAULT'
    );

INSERT INTO
    attendance_policy_locations (
        policy_location_id,
        policy_id,
        location_id,
        allowed_radius_meters,
        effective_from
    )
SELECT gen_random_uuid (), p.policy_id, l.location_id, 200, CURRENT_DATE
FROM
    attendance_policies p,
    work_locations l
WHERE
    p.policy_code = 'POL_DEFAULT'
    AND l.location_code = 'LOC_HQ'
    AND NOT EXISTS (
        SELECT 1
        FROM attendance_policy_locations apl
        WHERE
            apl.policy_id = p.policy_id
            AND apl.location_id = l.location_id
    );

INSERT INTO
    leave_types (
        leave_type_id,
        type_code,
        type_name,
        is_paid,
        default_days,
        requires_approval,
        status
    )
SELECT gen_random_uuid (), t.type_code, t.type_name, t.is_paid, t.default_days, TRUE, 'ACTIVE'
FROM (
        VALUES (
                'ANNUAL', 'Annual leave (nghi phep nam)', TRUE, 12.00::numeric
            ), (
                'SICK', 'Sick leave (nghi om)', TRUE, NULL::numeric
            ), (
                'UNPAID', 'Unpaid leave (nghi khong luong)', FALSE, NULL::numeric
            ), (
                'MATERNITY', 'Maternity leave (nghi thai san)', TRUE, NULL::numeric
            ), (
                'MARRIAGE', 'Marriage leave (nghi cuoi)', TRUE, 3.00::numeric
            ), (
                'BURIAL', 'Bereavement leave (nghi ma)', TRUE, 3.00::numeric
            )
    ) AS t (
        type_code, type_name, is_paid, default_days
    )
WHERE
    NOT EXISTS (
        SELECT 1
        FROM leave_types
        WHERE
            type_code = t.type_code
    );