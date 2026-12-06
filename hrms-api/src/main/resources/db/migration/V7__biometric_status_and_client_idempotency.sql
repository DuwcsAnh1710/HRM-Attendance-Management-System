-- =====================================================================
-- HRMS 3.0 — V7 (M5.1): allow REPLACED/PURGED tombstone states on
-- employee_biometric_profiles; add client idempotency key for punches.
-- =====================================================================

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

-- per ERD business rule 4: idempotency to prevent duplicate punches.
-- one row per client-generated UUID; NULL allowed for requests without one.
ALTER TABLE checkin_attempts
ADD COLUMN IF NOT EXISTS client_request_id VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uk_checkin_attempts_client_request ON checkin_attempts (client_request_id)
WHERE
    client_request_id IS NOT NULL;