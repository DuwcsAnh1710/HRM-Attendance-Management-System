-- =====================================================================
-- HRMS 3.0 — V5: remove transitional legacy auth tables (M1 verified),
-- add password_changed_at for strict token revocation on password change.
-- Drop both historical role-table names before their parent.
-- =====================================================================
DROP TABLE IF EXISTS user_roles;

DROP TABLE IF EXISTS legacy_user_roles;

DROP TABLE IF EXISTS legacy_users;

-- strict revocation support: tokens issued before a password change are rejected
ALTER TABLE employees
ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;

-- keep the invalidation list bounded: remove entries already expired
CREATE INDEX IF NOT EXISTS idx_invalidated_tokens_expiry ON invalidated_tokens (expiry_time);
