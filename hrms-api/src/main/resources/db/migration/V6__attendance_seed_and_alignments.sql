-- =====================================================================
-- HRMS 3.0 — V6: M4 attendance groundwork
--  - align ERD columns that V2 force-apply left out of entity mapping
--  - seed a default work location + attendance policy (from Flyway
--    placeholders; skipped when not provided)
-- =====================================================================

-- roles: assigned_at column exists in DB but was unmapped; nothing to change.

-- default work location (env-provided coordinates; Ho Chi Minh City fallback)
INSERT INTO work_locations (location_id, location_code, location_name, address, latitude, longitude, status, created_at)
SELECT gen_random_uuid(), 'LOC_HQ', 'Headquarters', 'Head Office',
       ${default_lat}::numeric, ${default_lng}::numeric, 'ACTIVE', NOW()
WHERE '${seed_location}' = 'true'
  AND NOT EXISTS (SELECT 1 FROM work_locations WHERE location_code = 'LOC_HQ');

-- default attendance policy: GPS required, face/liveness on, 100m accuracy cap
INSERT INTO
    attendance_policies (
        policy_id,
        policy_code,
        policy_name,
        require_face,
        require_liveness,
        require_gps,
        max_gps_accuracy_meters,
        face_match_threshold,
        effective_from,
        status
    )
SELECT
    gen_random_uuid (),
    'POL_DEFAULT',
    'Default attendance policy',
    FALSE,
    FALSE,
    TRUE,
    100,
    0.80,
    CURRENT_DATE,
    'ACTIVE'
WHERE
    '${seed_location}' = 'true'
    AND NOT EXISTS (
        SELECT 1
        FROM attendance_policies
        WHERE
            policy_code = 'POL_DEFAULT'
    );

-- link policy to HQ with 200m geofence
INSERT INTO
    attendance_policy_locations (
        policy_location_id,
        policy_id,
        location_id,
        allowed_radius_meters,
        effective_from
    )
SELECT gen_random_uuid (), p.policy_id, l.location_id, 200, CURRENT_DATE
FROM
    attendance_policies p,
    work_locations l
WHERE
    p.policy_code = 'POL_DEFAULT'
    AND l.location_code = 'LOC_HQ'
    AND '${seed_location}' = 'true'
    AND NOT EXISTS (
        SELECT 1
        FROM attendance_policy_locations apl
        WHERE
            apl.policy_id = p.policy_id
            AND apl.location_id = l.location_id
    );