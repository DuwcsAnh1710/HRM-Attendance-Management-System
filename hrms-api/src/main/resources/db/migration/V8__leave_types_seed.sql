-- =====================================================================
-- HRMS 3.0 — V8 (M6): seed standard Vietnamese labour-code leave types
-- Idempotent; default_days NULL = managed case-by-case by HR.
-- LIMITATION: no holiday calendar in ERD 3.0 → total_days is computed
-- from the employee's own shift schedule only.
-- =====================================================================
INSERT INTO
    leave_types (
        leave_type_id,
        type_code,
        type_name,
        is_paid,
        default_days,
        requires_approval,
        status
    )
SELECT gen_random_uuid (), t.type_code, t.type_name, t.is_paid, t.default_days, TRUE, 'ACTIVE'
FROM (
        VALUES (
                'ANNUAL', 'Annual leave (nghi phep nam)', TRUE, 12.00::numeric
            ), (
                'SICK', 'Sick leave (nghi om)', TRUE, NULL::numeric
            ), (
                'UNPAID', 'Unpaid leave (nghi khong luong)', FALSE, NULL::numeric
            ), (
                'MATERNITY', 'Maternity leave (nghi thai san)', TRUE, NULL::numeric
            ), (
                'MARRIAGE', 'Marriage leave (nghi cuoi)', TRUE, 3.00::numeric
            ), (
                'BURIAL', 'Bereavement leave (nghi ma)', TRUE, 3.00::numeric
            )
    ) AS t (
        type_code, type_name, is_paid, default_days
    )
WHERE
    NOT EXISTS (
        SELECT 1
        FROM leave_types
        WHERE
            type_code = t.type_code
    );