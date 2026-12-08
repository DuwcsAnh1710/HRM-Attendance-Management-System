ALTER TABLE employees
    ADD COLUMN nationality VARCHAR(100),
    ADD COLUMN place_of_origin VARCHAR(255),
    ADD COLUMN permanent_address VARCHAR(500),
    ADD COLUMN cccd_issue_date DATE,
    ADD COLUMN cccd_expiry_date DATE,
    ADD COLUMN identity_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN identity_verified_at TIMESTAMPTZ,
    ADD COLUMN identity_verification_method VARCHAR(30);

-- V1 already creates this index. Recovery schemas can lack the original constraint.
CREATE UNIQUE INDEX IF NOT EXISTS employees_cccd_number_key ON employees (cccd_number);
