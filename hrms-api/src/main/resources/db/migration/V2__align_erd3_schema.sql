-- =====================================================================
-- HRMS 3.0 — V2: Align existing schema with HRMS Physical ERD 3.0
-- Data Dictionary 3.0 is the source of truth.
-- Safe to re-run on a fresh V1 schema; tables not yet created are skipped.
-- NOTE: legacy tables (legacy_users, user_roles) are intentionally kept.
-- =====================================================================

-- ---------- 4.1 departments ----------
DO $$
BEGIN
    IF to_regclass('public.departments') IS NOT NULL THEN
        ALTER TABLE departments ADD COLUMN IF NOT EXISTS department_code VARCHAR(30);
        UPDATE departments SET department_code = 'DEPT_' || LPAD(md5(department_id::text), 8, '0')
        WHERE department_code IS NULL;
        ALTER TABLE departments ALTER COLUMN department_code SET NOT NULL;
        ALTER TABLE departments ALTER COLUMN department_name TYPE VARCHAR(150);
        ALTER TABLE departments ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_departments_status') THEN
            ALTER TABLE departments ADD CONSTRAINT chk_departments_status
                CHECK (status IN ('ACTIVE','INACTIVE'));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_departments_code') THEN
            CREATE UNIQUE INDEX uk_departments_code ON departments(department_code);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_departments_name') THEN
            ALTER TABLE departments ADD CONSTRAINT uk_departments_name UNIQUE (department_name);
        END IF;
    END IF;
END $$;

-- ---------- 4.2 positions ----------
DO $$
BEGIN
    IF to_regclass('public.positions') IS NOT NULL THEN
        ALTER TABLE positions ADD COLUMN IF NOT EXISTS position_code VARCHAR(30);
        UPDATE positions SET position_code = 'POS_' || LPAD(md5(position_id::text), 8, '0')
        WHERE position_code IS NULL;
        ALTER TABLE positions ALTER COLUMN position_code SET NOT NULL;
        ALTER TABLE positions ALTER COLUMN position_name TYPE VARCHAR(150);
        ALTER TABLE positions ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_positions_status') THEN
            ALTER TABLE positions ADD CONSTRAINT chk_positions_status
                CHECK (status IN ('ACTIVE','INACTIVE'));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_positions_code') THEN
            CREATE UNIQUE INDEX uk_positions_code ON positions(position_code);
        END IF;
    END IF;
END $$;

-- ---------- 4.3 employees ----------
DO $$
BEGIN
    IF to_regclass('public.employees') IS NOT NULL THEN
        ALTER TABLE employees ADD COLUMN IF NOT EXISTS employee_code VARCHAR(30);
        UPDATE employees SET employee_code = 'EMP_' || LPAD(md5(employee_id::text), 8, '0')
        WHERE employee_code IS NULL;
        ALTER TABLE employees ALTER COLUMN employee_code SET NOT NULL;
        ALTER TABLE employees ALTER COLUMN phone TYPE VARCHAR(30);
        ALTER TABLE employees RENAME COLUMN avatar TO avatar_url;
        -- ERD 3.0 status: ACTIVE / INACTIVE / ON_LEAVE / TERMINATED
        UPDATE employees SET status = 'INACTIVE' WHERE status = 'SUSPENDED';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_employees_status') THEN
            ALTER TABLE employees ADD CONSTRAINT chk_employees_status
                CHECK (status IN ('ACTIVE','INACTIVE','ON_LEAVE','TERMINATED'));
        END IF;
        -- ERD: UNIQUE lower(email)
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_employees_email_lower') THEN
            CREATE UNIQUE INDEX uk_employees_email_lower ON employees(LOWER(email));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_employees_code') THEN
            CREATE UNIQUE INDEX uk_employees_code ON employees(employee_code);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_employees_department_status') THEN
            CREATE INDEX idx_employees_department_status ON employees(department_id, status);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_employees_position_status') THEN
            CREATE INDEX idx_employees_position_status ON employees(position_id, status);
        END IF;
    END IF;
END $$;

-- ---------- 4.4 roles ----------
DO $$
BEGIN
    IF to_regclass('public.roles') IS NOT NULL THEN
        ALTER TABLE roles ALTER COLUMN role_name TYPE VARCHAR(100);
        ALTER TABLE roles ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
    END IF;
END $$;

-- ---------- 4.5 permissions ----------
DO $$
BEGIN
    IF to_regclass('public.permissions') IS NOT NULL THEN
        ALTER TABLE permissions ALTER COLUMN permission_name TYPE VARCHAR(150);
    END IF;
END $$;

-- ---------- 4.6 employee_roles: add assigned_by ----------
DO $$
BEGIN
    IF to_regclass('public.employee_roles') IS NOT NULL THEN
        ALTER TABLE employee_roles ADD COLUMN IF NOT EXISTS assigned_by UUID
            REFERENCES employees(employee_id) ON DELETE SET NULL;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_employee_roles_role') THEN
            CREATE INDEX idx_employee_roles_role ON employee_roles(role_id, employee_id);
        END IF;
    END IF;
END $$;

-- ---------- 4.8 work_shifts ----------
DO $$
BEGIN
    IF to_regclass('public.work_shifts') IS NOT NULL THEN
        ALTER TABLE work_shifts ADD COLUMN IF NOT EXISTS shift_code VARCHAR(30);
        UPDATE work_shifts SET shift_code = 'SH_' || LPAD(md5(shift_id::text), 8, '0')
        WHERE shift_code IS NULL;
        ALTER TABLE work_shifts ALTER COLUMN shift_code SET NOT NULL;
        ALTER TABLE work_shifts ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_shifts_status') THEN
            ALTER TABLE work_shifts ADD CONSTRAINT chk_work_shifts_status
                CHECK (status IN ('ACTIVE','INACTIVE'));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_shifts_break') THEN
            ALTER TABLE work_shifts ADD CONSTRAINT chk_work_shifts_break
                CHECK (break_minutes < (CASE WHEN is_overnight
                            THEN (24*60 - EXTRACT(EPOCH FROM start_time)/60)::int
                                 + (EXTRACT(EPOCH FROM end_time)/60)::int
                            ELSE (EXTRACT(EPOCH FROM end_time)/60)::int
                                 - (EXTRACT(EPOCH FROM start_time)/60)::int END));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_work_shifts_code') THEN
            CREATE UNIQUE INDEX uk_work_shifts_code ON work_shifts(shift_code);
        END IF;
    END IF;
END $$;

-- ---------- 4.9 employee_shift_assignments (rename + align) ----------
DO $$
BEGIN
    IF to_regclass('public.employee_shifts') IS NOT NULL
       AND to_regclass('public.employee_shift_assignments') IS NULL THEN
        ALTER TABLE employee_shifts RENAME TO employee_shift_assignments;
        ALTER TABLE employee_shift_assignments RENAME COLUMN employee_shift_id TO assignment_id;
        ALTER TABLE employee_shift_assignments ADD COLUMN IF NOT EXISTS assigned_by UUID
            REFERENCES employees(employee_id) ON DELETE SET NULL;
        ALTER TABLE employee_shift_assignments ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_assignments_shift') THEN
            CREATE INDEX idx_assignments_shift ON employee_shift_assignments(shift_id, effective_from);
        END IF;
    ELSIF to_regclass('public.employee_shift_assignments') IS NOT NULL THEN
        ALTER TABLE employee_shift_assignments ADD COLUMN IF NOT EXISTS assigned_by UUID
            REFERENCES employees(employee_id) ON DELETE SET NULL;
        ALTER TABLE employee_shift_assignments ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
    END IF;
END $$;

-- ---------- 4.18 attendances ----------
DO $$
BEGIN
    IF to_regclass('public.attendances') IS NOT NULL THEN
        -- add ERD columns (work_locations / attendance_policies created in V3)
        ALTER TABLE attendances ADD COLUMN IF NOT EXISTS location_id UUID REFERENCES work_locations(location_id) ON DELETE RESTRICT;
        ALTER TABLE attendances ADD COLUMN IF NOT EXISTS policy_id UUID REFERENCES attendance_policies(policy_id) ON DELETE RESTRICT;
        ALTER TABLE attendances ALTER COLUMN shift_id SET NOT NULL;
        -- ERD status: OPEN / COMPLETED / ABSENT / REVIEW_REQUIRED
        UPDATE attendances SET status = 'OPEN' WHERE status NOT IN ('OPEN','COMPLETED','ABSENT','REVIEW_REQUIRED');
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_attendances_status') THEN
            ALTER TABLE attendances ADD CONSTRAINT chk_attendances_status
                CHECK (status IN ('OPEN','COMPLETED','ABSENT','REVIEW_REQUIRED'));
        END IF;
        -- ERD: UNIQUE (employee_id, shift_id, work_date); replace V1 UNIQUE(employee_id, work_date)
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_attendances_emp_shift_date') THEN
            ALTER TABLE attendances DROP CONSTRAINT IF EXISTS attendances_employee_id_work_date_key;
            ALTER TABLE attendances ADD CONSTRAINT uk_attendances_emp_shift_date
                UNIQUE (employee_id, shift_id, work_date);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attendances_status_date') THEN
            CREATE INDEX idx_attendances_status_date ON attendances(work_date, status);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attendances_emp_date_desc') THEN
            CREATE INDEX idx_attendances_emp_date_desc ON attendances(employee_id, work_date DESC);
        END IF;
    END IF;
END $$;

-- ---------- 4.19 checkin_attempts (rename + align) ----------
DO $$
BEGIN
    IF to_regclass('public.checkin_logs') IS NOT NULL
       AND to_regclass('public.checkin_attempts') IS NULL THEN
        ALTER TABLE checkin_logs RENAME TO checkin_attempts;
        ALTER TABLE checkin_attempts RENAME COLUMN log_id TO attempt_id;
        ALTER TABLE checkin_attempts RENAME COLUMN attempt_time TO attempted_at;
        ALTER TABLE checkin_attempts RENAME COLUMN verification_method TO legacy_verification_method;
        ALTER TABLE checkin_attempts ADD COLUMN verification_method VARCHAR(20) NOT NULL DEFAULT 'FACE';
        ALTER TABLE checkin_attempts ADD COLUMN device_id UUID REFERENCES registered_devices(device_id) ON DELETE SET NULL;
        ALTER TABLE checkin_attempts ADD COLUMN profile_id UUID REFERENCES employee_biometric_profiles(profile_id) ON DELETE SET NULL;
        ALTER TABLE checkin_attempts ADD COLUMN location_id UUID REFERENCES work_locations(location_id) ON DELETE SET NULL;
        ALTER TABLE checkin_attempts ADD COLUMN policy_id UUID REFERENCES attendance_policies(policy_id) ON DELETE SET NULL;
        ALTER TABLE checkin_attempts ADD COLUMN face_match_score NUMERIC(6,5) CHECK (face_match_score BETWEEN 0 AND 1);
        ALTER TABLE checkin_attempts ADD COLUMN liveness_status VARCHAR(20) NOT NULL DEFAULT 'NOT_RUN'
            CHECK (liveness_status IN ('PASSED','FAILED','NOT_RUN','UNAVAILABLE'));
        ALTER TABLE checkin_attempts ADD COLUMN gps_accuracy_meters NUMERIC(8,2) CHECK (gps_accuracy_meters >= 0);
        ALTER TABLE checkin_attempts ADD COLUMN distance_from_location_meters NUMERIC(10,2) CHECK (distance_from_location_meters >= 0);
        ALTER TABLE checkin_attempts ADD COLUMN gps_status VARCHAR(20) NOT NULL DEFAULT 'UNAVAILABLE'
            CHECK (gps_status IN ('PASSED','FAILED','INACCURATE','UNAVAILABLE'));
        UPDATE checkin_attempts SET result_status = 'FAILED' WHERE result_status NOT IN ('SUCCESS','FAILED','PENDING_REVIEW');
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_attempts_result') THEN
            ALTER TABLE checkin_attempts ADD CONSTRAINT chk_attempts_result
                CHECK (result_status IN ('SUCCESS','FAILED','PENDING_REVIEW'));
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attempts_emp_time') THEN
            CREATE INDEX idx_attempts_emp_time ON checkin_attempts(employee_id, attempted_at DESC);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attempts_status_time') THEN
            CREATE INDEX idx_attempts_status_time ON checkin_attempts(result_status, attempted_at DESC);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attempts_device_time') THEN
            CREATE INDEX idx_attempts_device_time ON checkin_attempts(device_id, attempted_at DESC);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'idx_attempts_attendance') THEN
            CREATE INDEX idx_attempts_attendance ON checkin_attempts(attendance_id);
        END IF;
    END IF;
END $$;

-- ---------- 4.23 leave_types ----------
DO $$
BEGIN
    IF to_regclass('public.leave_types') IS NOT NULL THEN
        ALTER TABLE leave_types ADD COLUMN IF NOT EXISTS type_code VARCHAR(30);
        UPDATE leave_types SET type_code = 'LT_' || LPAD(md5(leave_type_id::text), 8, '0')
        WHERE type_code IS NULL;
        ALTER TABLE leave_types ALTER COLUMN type_code SET NOT NULL;
        ALTER TABLE leave_types ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_leave_types_status') THEN
            ALTER TABLE leave_types ADD CONSTRAINT chk_leave_types_status
                CHECK (status IN ('ACTIVE','INACTIVE'));
        END IF;
        ALTER TABLE leave_types ALTER COLUMN default_days TYPE NUMERIC(6,2);
        ALTER TABLE leave_types ALTER COLUMN default_days DROP NOT NULL;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_leave_types_days') THEN
            ALTER TABLE leave_types ADD CONSTRAINT chk_leave_types_days CHECK (default_days IS NULL OR default_days >= 0);
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE indexname = 'uk_leave_types_code') THEN
            CREATE UNIQUE INDEX uk_leave_types_code ON leave_types(type_code);
        END IF;
    END IF;
END $$;

-- ---------- 4.24 leave_requests / 4.25 leave_balances / 4.26 leave_approvals ----------
DO $$
BEGIN
    IF to_regclass('public.leave_requests') IS NOT NULL THEN
        ALTER TABLE leave_requests ALTER COLUMN total_days TYPE NUMERIC(6,2);
    END IF;
    IF to_regclass('public.leave_balances') IS NOT NULL THEN
        ALTER TABLE leave_balances ALTER COLUMN allocated_days TYPE NUMERIC(6,2);
        ALTER TABLE leave_balances ALTER COLUMN used_days TYPE NUMERIC(6,2);
        ALTER TABLE leave_balances ALTER COLUMN remaining_days TYPE NUMERIC(6,2);
        -- ERD 4.25: drop stricter composite check from V1 (ledger keeps sync, service enforces)
        ALTER TABLE leave_balances DROP CONSTRAINT IF EXISTS leave_balances_check;
    END IF;
    IF to_regclass('public.leave_approvals') IS NOT NULL THEN
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_leave_approvals_req_level') THEN
            ALTER TABLE leave_approvals ADD CONSTRAINT uk_leave_approvals_req_level UNIQUE (request_id, approval_level);
        END IF;
    END IF;
END $$;