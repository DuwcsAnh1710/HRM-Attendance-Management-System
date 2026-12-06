-- =====================================================================
-- HRMS 3.0 — V3: Create the 14 tables missing from V1, per ERD 3.0
-- Data Dictionary 3.0 is the source of truth. No legacy table touched.
-- =====================================================================

-- 4.11 work_locations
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

-- 4.12 attendance_policies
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

-- 4.13 attendance_policy_locations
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

-- 4.10 shift_assignment_days
CREATE TABLE IF NOT EXISTS shift_assignment_days (
    assignment_id UUID NOT NULL REFERENCES employee_shift_assignments (assignment_id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    PRIMARY KEY (assignment_id, day_of_week)
);

-- 4.14 registered_devices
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

-- 4.15 employee_biometric_profiles
CREATE TABLE IF NOT EXISTS employee_biometric_profiles (
    profile_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    embedding_ciphertext BYTEA NOT NULL,
    encryption_key_version VARCHAR(50) NOT NULL,
    embedding_dimension INTEGER NOT NULL CHECK (embedding_dimension > 0),
    model_version VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (
        status IN (
            'ACTIVE',
            'REVOKED',
            'EXPIRED'
        )
    ),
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

-- 4.16 biometric_consents
CREATE TABLE IF NOT EXISTS biometric_consents (
    consent_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    purpose VARCHAR(100) NOT NULL,
    policy_version VARCHAR(30) NOT NULL,
    consent_status VARCHAR(20) NOT NULL CHECK (
        consent_status IN (
            'RECORDED',
            'WITHDRAWN',
            'DECLINED'
        )
    ),
    consented_at TIMESTAMPTZ,
    withdrawn_at TIMESTAMPTZ,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4.17 biometric_profile_history
CREATE TABLE IF NOT EXISTS biometric_profile_history (
    history_id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    profile_id UUID NOT NULL REFERENCES employee_biometric_profiles (profile_id) ON DELETE CASCADE,
    employee_id UUID NOT NULL REFERENCES employees (employee_id) ON DELETE RESTRICT,
    action VARCHAR(30) NOT NULL CHECK (
        action IN (
            'ENROLLED',
            'REVOKED',
            'REPLACED',
            'EXPIRED'
        )
    ),
    performed_by UUID REFERENCES employees (employee_id) ON DELETE SET NULL,
    reason TEXT,
    performed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4.20 attendance_events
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

-- 4.21 attendance_adjustments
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

-- 4.22 attendance_adjustment_approvals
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

-- 4.27 leave_balance_transactions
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