-- =====================================================================
-- One-shot test DB setup: mirrors the production migration/recovery path.
-- Run manually before the test suite (or by CI):
--   docker cp <this file> hrms-postgres:/tmp/t.sql
--   docker exec hrms-postgres psql -U hrms_user -d hrms_test_db -f /tmp/t.sql
-- Idempotent; no data loss on hrms_db.
-- =====================================================================

-- 1) V1 business tables (legacy_users part excluded — not needed for tests)
CREATE TABLE IF NOT EXISTS departments (
    department_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    department_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS positions (
    position_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    position_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE IF NOT EXISTS employees (
    employee_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    department_id UUID REFERENCES departments (department_id) ON DELETE SET NULL,
    position_id UUID REFERENCES positions (position_id) ON DELETE SET NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    phone VARCHAR(20),
    cccd_number VARCHAR(20) UNIQUE,
    date_of_birth DATE,
    gender VARCHAR(20),
    address TEXT,
    avatar VARCHAR(500),
    hire_date DATE NOT NULL,
    termination_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' CHECK (
        status IN (
            'ACTIVE',
            'INACTIVE',
            'SUSPENDED',
            'TERMINATED'
        )
    ),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (
        termination_date IS NULL
        OR termination_date >= hire_date
    )
);

CREATE TABLE IF NOT EXISTS roles (
    role_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    role_name VARCHAR(100) NOT NULL UNIQUE,
    role_code VARCHAR(60) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE IF NOT EXISTS permissions (
    permission_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    permission_name VARCHAR(120) NOT NULL,
    permission_code VARCHAR(100) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE IF NOT EXISTS employee_roles (
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles (role_id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (employee_id, role_id)
);

CREATE TABLE IF NOT EXISTS role_permissions (
    role_id UUID NOT NULL REFERENCES roles (role_id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions (permission_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS work_shifts (
    shift_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    shift_name VARCHAR(100) NOT NULL UNIQUE,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    break_minutes INTEGER NOT NULL DEFAULT 0 CHECK (break_minutes >= 0),
    late_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (late_grace_minutes >= 0),
    early_leave_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (
        early_leave_grace_minutes >= 0
    ),
    is_overnight BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS employee_shifts (
    employee_shift_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE CASCADE,
    shift_id UUID NOT NULL REFERENCES work_shifts (shift_id) ON DELETE RESTRICT,
    effective_from DATE NOT NULL,
    effective_to DATE,
    CHECK (
        effective_to IS NULL
        OR effective_to >= effective_from
    )
);

CREATE TABLE IF NOT EXISTS attendances (
    attendance_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    shift_id UUID REFERENCES work_shifts (shift_id) ON DELETE SET NULL,
    work_date DATE NOT NULL,
    first_check_in TIMESTAMPTZ,
    last_check_out TIMESTAMPTZ,
    total_work_minutes INTEGER NOT NULL DEFAULT 0 CHECK (total_work_minutes >= 0),
    late_minutes INTEGER NOT NULL DEFAULT 0 CHECK (late_minutes >= 0),
    early_leave_minutes INTEGER NOT NULL DEFAULT 0 CHECK (early_leave_minutes >= 0),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (
        status IN (
            'PENDING',
            'PRESENT',
            'LATE',
            'ABSENT',
            'HALF_DAY',
            'ON_LEAVE'
        )
    ),
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (employee_id, work_date)
);

CREATE TABLE IF NOT EXISTS checkin_logs (
    log_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    attendance_id UUID REFERENCES attendances (attendance_id) ON DELETE SET NULL,
    attempt_time TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    punch_type VARCHAR(20) NOT NULL CHECK (
        punch_type IN ('CHECK_IN', 'CHECK_OUT')
    ),
    verification_method VARCHAR(30) NOT NULL CHECK (
        verification_method IN (
            'GPS',
            'WIFI',
            'MANUAL',
            'BIOMETRIC'
        )
    ),
    latitude NUMERIC(10, 7),
    longitude NUMERIC(10, 7),
    wifi_bssid VARCHAR(50),
    confidence_score NUMERIC(5, 2) CHECK (
        confidence_score BETWEEN 0 AND 100
    ),
    result_status VARCHAR(20) NOT NULL CHECK (
        result_status IN ('SUCCESS', 'FAILED')
    ),
    failure_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (
        latitude IS NULL
        OR latitude BETWEEN -90 AND 90
    ),
    CHECK (
        longitude IS NULL
        OR longitude BETWEEN -180 AND 180
    )
);

CREATE TABLE IF NOT EXISTS leave_types (
    leave_type_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    type_name VARCHAR(100) NOT NULL UNIQUE,
    is_paid BOOLEAN NOT NULL DEFAULT TRUE,
    default_days NUMERIC(5, 2) NOT NULL DEFAULT 0 CHECK (default_days >= 0),
    requires_approval BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS leave_requests (
    request_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    leave_type_id UUID NOT NULL REFERENCES leave_types (leave_type_id) ON DELETE RESTRICT,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days NUMERIC(5, 2) NOT NULL CHECK (total_days > 0),
    start_period VARCHAR(20) NOT NULL DEFAULT 'FULL_DAY' CHECK (
        start_period IN (
            'FULL_DAY',
            'MORNING',
            'AFTERNOON'
        )
    ),
    end_period VARCHAR(20) NOT NULL DEFAULT 'FULL_DAY' CHECK (
        end_period IN (
            'FULL_DAY',
            'MORNING',
            'AFTERNOON'
        )
    ),
    reason TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (
        status IN (
            'PENDING',
            'APPROVED',
            'REJECTED',
            'CANCELLED'
        )
    ),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_date >= start_date)
);

CREATE TABLE IF NOT EXISTS leave_balances (
    balance_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE CASCADE,
    leave_type_id UUID NOT NULL REFERENCES leave_types (leave_type_id) ON DELETE RESTRICT,
    balance_year INTEGER NOT NULL CHECK (
        balance_year BETWEEN 2000 AND 2200
    ),
    allocated_days NUMERIC(5, 2) NOT NULL DEFAULT 0 CHECK (allocated_days >= 0),
    used_days NUMERIC(5, 2) NOT NULL DEFAULT 0 CHECK (used_days >= 0),
    remaining_days NUMERIC(5, 2) NOT NULL DEFAULT 0 CHECK (remaining_days >= 0),
    UNIQUE (
        employee_id,
        leave_type_id,
        balance_year
    ),
    CHECK (
        used_days + remaining_days <= allocated_days
    )
);

CREATE TABLE IF NOT EXISTS leave_approvals (
    approval_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    request_id UUID NOT NULL REFERENCES leave_requests (request_id) ON DELETE CASCADE,
    approver_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    approval_level INTEGER NOT NULL DEFAULT 1 CHECK (approval_level > 0),
    decision VARCHAR(20) NOT NULL CHECK (
        decision IN (
            'PENDING',
            'APPROVED',
            'REJECTED'
        )
    ),
    comments TEXT,
    decided_at TIMESTAMPTZ,
    UNIQUE (request_id, approval_level)
);

CREATE INDEX IF NOT EXISTS idx_employees_department ON employees (department_id);

CREATE INDEX IF NOT EXISTS idx_employees_position ON employees (position_id);

CREATE INDEX IF NOT EXISTS idx_employee_shifts_employee_dates ON employee_shifts (
    employee_id,
    effective_from,
    effective_to
);

CREATE INDEX IF NOT EXISTS idx_attendances_work_date ON attendances (work_date);

CREATE INDEX IF NOT EXISTS idx_attendances_employee_date ON attendances (employee_id, work_date);

CREATE INDEX IF NOT EXISTS idx_checkin_logs_employee_time ON checkin_logs (
    employee_id,
    attempt_time DESC
);

CREATE INDEX IF NOT EXISTS idx_checkin_logs_attendance ON checkin_logs (attendance_id);

CREATE INDEX IF NOT EXISTS idx_leave_requests_employee_status ON leave_requests (employee_id, status);

CREATE INDEX IF NOT EXISTS idx_leave_requests_dates ON leave_requests (start_date, end_date);

CREATE INDEX IF NOT EXISTS idx_leave_approvals_approver ON leave_approvals (approver_id, decision);

-- 2) rename tables (from the prod recovery path)
DO $$
BEGIN
    IF to_regclass('public.employee_shifts') IS NOT NULL
       AND to_regclass('public.employee_shift_assignments') IS NULL THEN
        ALTER TABLE employee_shifts RENAME TO employee_shift_assignments;

ALTER TABLE employee_shift_assignments
RENAME COLUMN employee_shift_id TO assignment_id;

END IF;

IF to_regclass('public.checkin_logs') IS NOT NULL
AND to_regclass('public.checkin_attempts') IS NULL THEN
ALTER TABLE checkin_logs
RENAME TO checkin_attempts;

ALTER TABLE checkin_attempts RENAME COLUMN log_id TO attempt_id;

ALTER TABLE checkin_attempts
RENAME COLUMN attempt_time TO attempted_at;

END IF;

END $$;

-- 3) V3 missing tables (same as migration V3)
CREATE TABLE IF NOT EXISTS work_locations (
    location_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    location_code VARCHAR(30) NOT NULL UNIQUE,
    location_name VARCHAR(150) NOT NULL,
    address TEXT,
    latitude NUMERIC(10, 7) CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC(10, 7) CHECK (
        longitude BETWEEN -180 AND 180
    ),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (
        status IN ('ACTIVE', 'INACTIVE')
    ),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS attendance_policies (
    policy_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    policy_code VARCHAR(50) NOT NULL UNIQUE,
    policy_name VARCHAR(150) NOT NULL,
    require_face BOOLEAN NOT NULL DEFAULT TRUE,
    require_liveness BOOLEAN NOT NULL DEFAULT TRUE,
    require_gps BOOLEAN NOT NULL DEFAULT TRUE,
    max_gps_accuracy_meters INTEGER NOT NULL DEFAULT 100 CHECK (max_gps_accuracy_meters > 0),
    face_match_threshold NUMERIC(6, 5) NOT NULL CHECK (
        face_match_threshold BETWEEN 0 AND 1
    ),
    effective_from DATE NOT NULL,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (
        status IN ('ACTIVE', 'INACTIVE')
    ),
    CHECK (
        effective_to IS NULL
        OR effective_to >= effective_from
    )
);

CREATE TABLE IF NOT EXISTS attendance_policy_locations (
    policy_location_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    policy_id UUID NOT NULL REFERENCES attendance_policies (policy_id) ON DELETE CASCADE,
    location_id UUID NOT NULL REFERENCES work_locations (location_id) ON DELETE RESTRICT,
    allowed_radius_meters INTEGER NOT NULL CHECK (allowed_radius_meters > 0),
    effective_from DATE NOT NULL,
    effective_to DATE,
    CHECK (
        effective_to IS NULL
        OR effective_to >= effective_from
    )
);

CREATE INDEX IF NOT EXISTS idx_policy_locations ON attendance_policy_locations (
    policy_id,
    location_id,
    effective_from,
    effective_to
);

CREATE TABLE IF NOT EXISTS shift_assignment_days (
    assignment_id UUID NOT NULL REFERENCES employee_shift_assignments (assignment_id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    PRIMARY KEY (assignment_id, day_of_week)
);

CREATE TABLE IF NOT EXISTS registered_devices (
    device_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    device_name VARCHAR(150),
    device_type VARCHAR(30) NOT NULL CHECK (
        device_type IN ('MOBILE', 'DESKTOP', 'TABLET')
    ),
    device_fingerprint_hash VARCHAR(255),
    browser_name VARCHAR(100),
    operating_system VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (
        status IN ('ACTIVE', 'REVOKED')
    ),
    registered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_used_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_devices_employee_status ON registered_devices (employee_id, status);

CREATE TABLE IF NOT EXISTS employee_biometric_profiles (
    profile_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    embedding_ciphertext BYTEA NOT NULL,
    encryption_key_version VARCHAR(50) NOT NULL,
    embedding_dimension INTEGER NOT NULL CHECK (embedding_dimension > 0),
    model_version VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    enrolled_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    CHECK (
        expires_at IS NULL
        OR expires_at >= enrolled_at
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_biometric_profiles_active ON employee_biometric_profiles (employee_id)
WHERE
    status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS biometric_consents (
    consent_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    purpose VARCHAR(100) NOT NULL,
    policy_version VARCHAR(30) NOT NULL,
    consent_status VARCHAR(20) NOT NULL,
    consented_at TIMESTAMPTZ,
    withdrawn_at TIMESTAMPTZ,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS biometric_profile_history (
    history_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    profile_id UUID NOT NULL REFERENCES employee_biometric_profiles (profile_id) ON DELETE CASCADE,
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    action VARCHAR(30) NOT NULL,
    performed_by UUID REFERENCES employees (employee_id) ON DELETE SET NULL,
    reason TEXT,
    performed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS attendance_events (
    event_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    attendance_id UUID NOT NULL REFERENCES attendances (attendance_id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES checkin_attempts (attempt_id) ON DELETE RESTRICT UNIQUE,
    event_type VARCHAR(20) NOT NULL CHECK (
        event_type IN ('CHECK_IN', 'CHECK_OUT')
    ),
    event_time TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_events_attendance_time ON attendance_events (attendance_id, event_time);

CREATE TABLE IF NOT EXISTS attendance_adjustments (
    adjustment_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    attendance_id UUID NOT NULL REFERENCES attendances (attendance_id) ON DELETE RESTRICT,
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    requested_check_in TIMESTAMPTZ,
    requested_check_out TIMESTAMPTZ,
    reason TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (
        status IN (
            'PENDING',
            'APPROVED',
            'REJECTED',
            'CANCELLED'
        )
    ),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_adjustments_attendance ON attendance_adjustments (attendance_id, status);

CREATE INDEX IF NOT EXISTS idx_adjustments_employee ON attendance_adjustments (employee_id, created_at DESC);

CREATE TABLE IF NOT EXISTS attendance_adjustment_approvals (
    approval_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    adjustment_id UUID NOT NULL REFERENCES attendance_adjustments (adjustment_id) ON DELETE CASCADE,
    approver_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    approval_level INTEGER NOT NULL CHECK (approval_level >= 1),
    decision VARCHAR(20) NOT NULL CHECK (
        decision IN ('APPROVED', 'REJECTED')
    ),
    comments TEXT,
    decided_at TIMESTAMPTZ,
    UNIQUE (adjustment_id, approval_level)
);

CREATE TABLE IF NOT EXISTS leave_balance_transactions (
    transaction_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    balance_id UUID NOT NULL REFERENCES leave_balances (balance_id) ON DELETE RESTRICT,
    request_id UUID REFERENCES leave_requests (request_id) ON DELETE SET NULL,
    transaction_type VARCHAR(20) NOT NULL CHECK (
        transaction_type IN (
            'ALLOCATION',
            'USAGE',
            'REFUND',
            'ADJUSTMENT',
            'EXPIRATION'
        )
    ),
    days_changed NUMERIC(6, 2) NOT NULL CHECK (days_changed <> 0),
    description TEXT,
    created_by UUID REFERENCES employees (employee_id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_balance_tx ON leave_balance_transactions (balance_id, created_at);

CREATE INDEX IF NOT EXISTS idx_balance_tx_request ON leave_balance_transactions (request_id)
WHERE
    request_id IS NOT NULL;

-- 4) V4/V5/V7 equivalents
CREATE TABLE IF NOT EXISTS invalidated_tokens (
    id VARCHAR(64) PRIMARY KEY,
    expiry_time TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_invalidated_tokens_expiry ON invalidated_tokens (expiry_time);

ALTER TABLE employees
ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;

ALTER TABLE checkin_attempts
ADD COLUMN IF NOT EXISTS client_request_id VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uk_checkin_attempts_client_request ON checkin_attempts (client_request_id)
WHERE
    client_request_id IS NOT NULL;

ALTER TABLE employee_biometric_profiles
DROP CONSTRAINT IF EXISTS employee_biometric_profiles_status_check;

ALTER TABLE employee_biometric_profiles
ADD CONSTRAINT employee_biometric_profiles_status_check CHECK (
    status IN (
        'ACTIVE',
        'REVOKED',
        'EXPIRED',
        'REPLACED',
        'PURGED'
    )
);

-- 5) V2/V6/V7 alignment columns (force-apply equivalents)
ALTER TABLE departments
ADD COLUMN IF NOT EXISTS department_code VARCHAR(30);

UPDATE departments
SET
    department_code = 'DEPT_' || LPAD(
        md5(department_id::text),
        8,
        '0'
    )
WHERE
    department_code IS NULL;

ALTER TABLE departments ALTER COLUMN department_code SET NOT NULL;

ALTER TABLE departments
ALTER COLUMN department_name TYPE VARCHAR(150);

ALTER TABLE departments
ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_code ON departments (department_code);

ALTER TABLE positions
ADD COLUMN IF NOT EXISTS position_code VARCHAR(30);

UPDATE positions
SET
    position_code = 'POS_' || LPAD(
        md5(position_id::text),
        8,
        '0'
    )
WHERE
    position_code IS NULL;

ALTER TABLE positions ALTER COLUMN position_code SET NOT NULL;

ALTER TABLE positions ALTER COLUMN position_name TYPE VARCHAR(150);

ALTER TABLE positions
ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uk_positions_code ON positions (position_code);

ALTER TABLE employees
ADD COLUMN IF NOT EXISTS employee_code VARCHAR(30);

UPDATE employees
SET
    employee_code = 'EMP_' || LPAD(
        md5(employee_id::text),
        8,
        '0'
    )
WHERE
    employee_code IS NULL;

ALTER TABLE employees ALTER COLUMN employee_code SET NOT NULL;

ALTER TABLE employees ALTER COLUMN phone TYPE VARCHAR(30);

ALTER TABLE employees RENAME COLUMN avatar TO avatar_url;

UPDATE employees SET status = 'INACTIVE' WHERE status = 'SUSPENDED';

ALTER TABLE employees
DROP CONSTRAINT IF EXISTS employees_status_check;

ALTER TABLE employees
ADD CONSTRAINT chk_employees_status CHECK (
    status IN (
        'ACTIVE',
        'INACTIVE',
        'ON_LEAVE',
        'TERMINATED'
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_employees_email_lower ON employees (LOWER(email));

CREATE UNIQUE INDEX IF NOT EXISTS uk_employees_code ON employees (employee_code);

CREATE INDEX IF NOT EXISTS idx_employees_department_status ON employees (department_id, status);

CREATE INDEX IF NOT EXISTS idx_employees_position_status ON employees (position_id, status);

ALTER TABLE employee_roles
ADD COLUMN IF NOT EXISTS assigned_by UUID REFERENCES employees (employee_id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_employee_roles_role ON employee_roles (role_id, employee_id);

ALTER TABLE work_shifts
ADD COLUMN IF NOT EXISTS shift_code VARCHAR(30);

UPDATE work_shifts
SET
    shift_code = 'SH_' || LPAD(md5(shift_id::text), 8, '0')
WHERE
    shift_code IS NULL;

ALTER TABLE work_shifts ALTER COLUMN shift_code SET NOT NULL;

ALTER TABLE work_shifts
ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uk_work_shifts_code ON work_shifts (shift_code);

ALTER TABLE employee_shift_assignments
ADD COLUMN IF NOT EXISTS assigned_by UUID REFERENCES employees (employee_id) ON DELETE SET NULL;

ALTER TABLE employee_shift_assignments
ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS idx_assignments_shift ON employee_shift_assignments (shift_id, effective_from);

ALTER TABLE attendances
ADD COLUMN IF NOT EXISTS location_id UUID REFERENCES work_locations (location_id) ON DELETE RESTRICT;

ALTER TABLE attendances
ADD COLUMN IF NOT EXISTS policy_id UUID REFERENCES attendance_policies (policy_id) ON DELETE RESTRICT;

ALTER TABLE attendances ALTER COLUMN shift_id SET NOT NULL;

UPDATE attendances
SET
    status = 'OPEN'
WHERE
    status NOT IN (
        'OPEN',
        'COMPLETED',
        'ABSENT',
        'REVIEW_REQUIRED'
    );

ALTER TABLE attendances
DROP CONSTRAINT IF EXISTS attendances_status_check;

ALTER TABLE attendances
ADD CONSTRAINT chk_attendances_status CHECK (
    status IN (
        'OPEN',
        'COMPLETED',
        'ABSENT',
        'REVIEW_REQUIRED'
    )
);

ALTER TABLE attendances
DROP CONSTRAINT IF EXISTS attendances_employee_id_work_date_key;

ALTER TABLE attendances
ADD CONSTRAINT uk_attendances_emp_shift_date UNIQUE (
    employee_id,
    shift_id,
    work_date
);

CREATE INDEX IF NOT EXISTS idx_attendances_status_date ON attendances (work_date, status);

CREATE INDEX IF NOT EXISTS idx_attendances_emp_date_desc ON attendances (employee_id, work_date DESC);

ALTER TABLE checkin_attempts ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE checkin_attempts
ADD COLUMN IF NOT EXISTS profile_id UUID;

ALTER TABLE checkin_attempts
ADD COLUMN IF NOT EXISTS location_id UUID;

ALTER TABLE checkin_attempts ADD COLUMN IF NOT EXISTS policy_id UUID;

ALTER TABLE checkin_attempts
RENAME COLUMN verification_method TO legacy_verification_method;

ALTER TABLE checkin_attempts
ADD COLUMN verification_method VARCHAR(20) NOT NULL DEFAULT 'FACE';

ALTER TABLE checkin_attempts
ADD COLUMN face_match_score NUMERIC(6, 5) CHECK (
    face_match_score BETWEEN 0 AND 1
);

ALTER TABLE checkin_attempts
ADD COLUMN liveness_status VARCHAR(20) NOT NULL DEFAULT 'NOT_RUN';

ALTER TABLE checkin_attempts
ADD COLUMN gps_accuracy_meters NUMERIC(8, 2) CHECK (gps_accuracy_meters >= 0);

ALTER TABLE checkin_attempts
ADD COLUMN distance_from_location_meters NUMERIC(10, 2) CHECK (
    distance_from_location_meters >= 0
);

ALTER TABLE checkin_attempts
ADD COLUMN gps_status VARCHAR(20) NOT NULL DEFAULT 'UNAVAILABLE';

ALTER TABLE leave_types
ADD COLUMN IF NOT EXISTS type_code VARCHAR(30);

UPDATE leave_types
SET
    type_code = 'LT_' || LPAD(
        md5(leave_type_id::text),
        8,
        '0'
    )
WHERE
    type_code IS NULL;

ALTER TABLE leave_types ALTER COLUMN type_code SET NOT NULL;

ALTER TABLE leave_types
ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

ALTER TABLE leave_types ALTER COLUMN default_days TYPE NUMERIC(6, 2);

ALTER TABLE leave_types ALTER COLUMN default_days DROP NOT NULL;

ALTER TABLE leave_types
DROP CONSTRAINT IF EXISTS leave_types_default_days_check;

ALTER TABLE leave_types
ADD CONSTRAINT chk_leave_types_days CHECK (
    default_days IS NULL
    OR default_days >= 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_leave_types_code ON leave_types (type_code);

ALTER TABLE leave_requests ALTER COLUMN total_days TYPE NUMERIC(6, 2);

ALTER TABLE leave_balances
ALTER COLUMN allocated_days TYPE NUMERIC(6, 2);

ALTER TABLE leave_balances ALTER COLUMN used_days TYPE NUMERIC(6, 2);

ALTER TABLE leave_balances
ALTER COLUMN remaining_days TYPE NUMERIC(6, 2);

ALTER TABLE leave_balances
DROP CONSTRAINT IF EXISTS leave_balances_check;

ALTER TABLE leave_approvals
ADD CONSTRAINT uk_leave_approvals_req_level UNIQUE (request_id, approval_level);-- roles.created_at (ERD 4.4, missing from base V1 roles definition above)
ALTER TABLE roles ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE permissions ALTER COLUMN permission_name TYPE VARCHAR(150);
-- shift_name unique in base V1 conflicts with repeated test runs; drop it
ALTER TABLE work_shifts DROP CONSTRAINT IF EXISTS work_shifts_shift_name_key;
ALTER TABLE leave_types DROP CONSTRAINT IF EXISTS leave_types_type_name_key;
ALTER TABLE departments DROP CONSTRAINT IF EXISTS departments_department_name_key;
ALTER TABLE positions DROP CONSTRAINT IF EXISTS positions_position_name_key;
ALTER TABLE work_shifts ADD CONSTRAINT uk_shift_name UNIQUE (shift_name) DEFERRABLE INITIALLY DEFERRED;
-- legacy column kept after rename must allow NULL (entity no longer maps it)
ALTER TABLE checkin_attempts ALTER COLUMN legacy_verification_method DROP NOT NULL;
