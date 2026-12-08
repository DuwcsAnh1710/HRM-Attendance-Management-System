ALTER TABLE registered_devices
    DROP CONSTRAINT IF EXISTS registered_devices_status_check,
    ADD CONSTRAINT registered_devices_status_check CHECK (status IN ('ACTIVE', 'LOCKED', 'REVOKED'));
