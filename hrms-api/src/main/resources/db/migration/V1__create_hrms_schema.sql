CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Transitional tables for the retained legacy authentication API.
-- These will be removed after auth is migrated to employees + RBAC.
CREATE TABLE legacy_users (
    id VARCHAR(36) PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    birth_date DATE
);

CREATE TABLE legacy_user_roles (
    user_id VARCHAR(36) NOT NULL REFERENCES legacy_users(id) ON DELETE CASCADE,
    roles VARCHAR(50)
);

CREATE TABLE departments (
    department_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE positions (
    position_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    position_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE employees (
    employee_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id UUID REFERENCES departments(department_id) ON DELETE SET NULL,
    position_id UUID REFERENCES positions(position_id) ON DELETE SET NULL,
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
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE','INACTIVE','SUSPENDED','TERMINATED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (termination_date IS NULL OR termination_date >= hire_date)
);

CREATE TABLE roles (
    role_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    role_name VARCHAR(100) NOT NULL UNIQUE,
    role_code VARCHAR(60) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE permissions (
    permission_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    permission_name VARCHAR(120) NOT NULL,
    permission_code VARCHAR(100) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE employee_roles (
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(role_id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (employee_id, role_id)
);

CREATE TABLE role_permissions (
    role_id UUID NOT NULL REFERENCES roles(role_id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(permission_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE work_shifts (
    shift_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shift_name VARCHAR(100) NOT NULL UNIQUE,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    break_minutes INTEGER NOT NULL DEFAULT 0 CHECK (break_minutes >= 0),
    late_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (late_grace_minutes >= 0),
    early_leave_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (early_leave_grace_minutes >= 0),
    is_overnight BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE employee_shifts (
    employee_shift_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE CASCADE,
    shift_id UUID NOT NULL REFERENCES work_shifts(shift_id) ON DELETE RESTRICT,
    effective_from DATE NOT NULL,
    effective_to DATE,
    CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE TABLE attendances (
    attendance_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    shift_id UUID REFERENCES work_shifts(shift_id) ON DELETE SET NULL,
    work_date DATE NOT NULL,
    first_check_in TIMESTAMPTZ,
    last_check_out TIMESTAMPTZ,
    total_work_minutes INTEGER NOT NULL DEFAULT 0 CHECK (total_work_minutes >= 0),
    late_minutes INTEGER NOT NULL DEFAULT 0 CHECK (late_minutes >= 0),
    early_leave_minutes INTEGER NOT NULL DEFAULT 0 CHECK (early_leave_minutes >= 0),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','PRESENT','LATE','ABSENT','HALF_DAY','ON_LEAVE')),
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (employee_id, work_date)
);

CREATE TABLE checkin_logs (
    log_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    attendance_id UUID REFERENCES attendances(attendance_id) ON DELETE SET NULL,
    attempt_time TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    punch_type VARCHAR(20) NOT NULL CHECK (punch_type IN ('CHECK_IN','CHECK_OUT')),
    verification_method VARCHAR(30) NOT NULL CHECK (verification_method IN ('GPS','WIFI','MANUAL','BIOMETRIC')),
    latitude NUMERIC(10,7),
    longitude NUMERIC(10,7),
    wifi_bssid VARCHAR(50),
    confidence_score NUMERIC(5,2) CHECK (confidence_score BETWEEN 0 AND 100),
    result_status VARCHAR(20) NOT NULL CHECK (result_status IN ('SUCCESS','FAILED')),
    failure_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
    CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180)
);

CREATE TABLE leave_types (
    leave_type_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type_name VARCHAR(100) NOT NULL UNIQUE,
    is_paid BOOLEAN NOT NULL DEFAULT TRUE,
    default_days NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (default_days >= 0),
    requires_approval BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE leave_requests (
    request_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    leave_type_id UUID NOT NULL REFERENCES leave_types(leave_type_id) ON DELETE RESTRICT,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days NUMERIC(5,2) NOT NULL CHECK (total_days > 0),
    start_period VARCHAR(20) NOT NULL DEFAULT 'FULL_DAY'
        CHECK (start_period IN ('FULL_DAY','MORNING','AFTERNOON')),
    end_period VARCHAR(20) NOT NULL DEFAULT 'FULL_DAY'
        CHECK (end_period IN ('FULL_DAY','MORNING','AFTERNOON')),
    reason TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_date >= start_date)
);

CREATE TABLE leave_balances (
    balance_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE CASCADE,
    leave_type_id UUID NOT NULL REFERENCES leave_types(leave_type_id) ON DELETE RESTRICT,
    balance_year INTEGER NOT NULL CHECK (balance_year BETWEEN 2000 AND 2200),
    allocated_days NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (allocated_days >= 0),
    used_days NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (used_days >= 0),
    remaining_days NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (remaining_days >= 0),
    UNIQUE (employee_id, leave_type_id, balance_year),
    CHECK (used_days + remaining_days <= allocated_days)
);

CREATE TABLE leave_approvals (
    approval_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES leave_requests(request_id) ON DELETE CASCADE,
    approver_id UUID NOT NULL REFERENCES employees(employee_id) ON DELETE RESTRICT,
    approval_level INTEGER NOT NULL DEFAULT 1 CHECK (approval_level > 0),
    decision VARCHAR(20) NOT NULL CHECK (decision IN ('PENDING','APPROVED','REJECTED')),
    comments TEXT,
    decided_at TIMESTAMPTZ,
    UNIQUE (request_id, approval_level)
);

CREATE INDEX idx_employees_department ON employees(department_id);
CREATE INDEX idx_employees_position ON employees(position_id);
CREATE INDEX idx_employee_shifts_employee_dates ON employee_shifts(employee_id, effective_from, effective_to);
CREATE INDEX idx_attendances_work_date ON attendances(work_date);
CREATE INDEX idx_attendances_employee_date ON attendances(employee_id, work_date);
CREATE INDEX idx_checkin_logs_employee_time ON checkin_logs(employee_id, attempt_time DESC);
CREATE INDEX idx_checkin_logs_attendance ON checkin_logs(attendance_id);
CREATE INDEX idx_leave_requests_employee_status ON leave_requests(employee_id, status);
CREATE INDEX idx_leave_requests_dates ON leave_requests(start_date, end_date);
CREATE INDEX idx_leave_approvals_approver ON leave_approvals(approver_id, decision);
