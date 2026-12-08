-- Replace the V1 status checks and their V2 or baseline equivalents.
ALTER TABLE employees
    DROP CONSTRAINT IF EXISTS employees_status_check,
    DROP CONSTRAINT IF EXISTS chk_employees_status,
    ADD CONSTRAINT chk_employees_status
        CHECK (status IN ('ACTIVE', 'INACTIVE', 'ON_LEAVE', 'TERMINATED'));

ALTER TABLE attendances
    DROP CONSTRAINT IF EXISTS attendances_status_check,
    DROP CONSTRAINT IF EXISTS chk_attendances_status,
    ALTER COLUMN status SET DEFAULT 'OPEN',
    ADD CONSTRAINT chk_attendances_status
        CHECK (status IN ('OPEN', 'COMPLETED', 'ABSENT', 'REVIEW_REQUIRED'));

ALTER TABLE checkin_attempts
    DROP CONSTRAINT IF EXISTS checkin_logs_result_status_check,
    DROP CONSTRAINT IF EXISTS checkin_attempts_result_status_check,
    DROP CONSTRAINT IF EXISTS chk_attempts_result,
    ADD CONSTRAINT chk_attempts_result
        CHECK (result_status IN ('SUCCESS', 'FAILED', 'PENDING_REVIEW'));

-- Some recovery baselines omit the legacy column. Keep its historical values
-- where it exists and permit new attempts that only use verification_method.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_catalog.pg_attribute
        WHERE attrelid = 'checkin_attempts'::regclass
          AND attname = 'legacy_verification_method'
          AND attnum > 0
          AND NOT attisdropped
          AND attnotnull
    ) THEN
        ALTER TABLE checkin_attempts
            ALTER COLUMN legacy_verification_method DROP NOT NULL;
    END IF;
END $$;
