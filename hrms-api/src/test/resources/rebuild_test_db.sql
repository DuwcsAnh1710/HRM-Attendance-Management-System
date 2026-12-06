-- apply missing code columns + backfill + indexes after rebuild_schema.sql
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

DROP INDEX IF EXISTS uk_departments_code;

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

DROP INDEX IF EXISTS uk_positions_code;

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

DROP INDEX IF EXISTS uk_employees_code;

CREATE UNIQUE INDEX IF NOT EXISTS uk_employees_code ON employees (employee_code);

DROP INDEX IF EXISTS uk_employees_email_lower;

CREATE UNIQUE INDEX IF NOT EXISTS uk_employees_email_lower ON employees (LOWER(email));

ALTER TABLE work_shifts
ADD COLUMN IF NOT EXISTS shift_code VARCHAR(30);

UPDATE work_shifts
SET
    shift_code = 'SH_' || LPAD(md5(shift_id::text), 8, '0')
WHERE
    shift_code IS NULL;

ALTER TABLE work_shifts ALTER COLUMN shift_code SET NOT NULL;

DROP INDEX IF EXISTS uk_work_shifts_code;

CREATE UNIQUE INDEX IF NOT EXISTS uk_work_shifts_code ON work_shifts (shift_code);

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

DROP INDEX IF EXISTS uk_leave_types_code;

CREATE UNIQUE INDEX IF NOT EXISTS uk_leave_types_code ON leave_types (type_code);

ALTER TABLE attendances
DROP CONSTRAINT IF EXISTS attendances_status_check;

ALTER TABLE attendances
ADD CONSTRAINT attendances_status_check CHECK (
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