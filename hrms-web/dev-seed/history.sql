-- Idempotent SQL backfill for DEMO data ONLY.
-- Requires seed.mjs --step=setup to have created DEMO_ departments, positions, employees, shifts, and shift assignments.
-- Scope guard: ONLY touches employees where employee_code LIKE 'DEMO_%' AND email LIKE '%@demo.hrms.local'.
-- Never modifies EMP_ADMIN (admin@hrms.local) or any non-DEMO row.

BEGIN;

-- 1. Assign extra RBAC roles (keeping default EMPLOYEE so HR/Manager retain personal check-in & leave request rights)
INSERT INTO employee_roles (employee_id, role_id, assigned_at)
SELECT e.employee_id, r.role_id, now()
FROM employees e
JOIN (VALUES
  ('DEMO_ADMIN', 'ADMIN'),
  ('DEMO_HR01', 'HR'),
  ('DEMO_HR02', 'HR'),
  ('DEMO_MGR_IT', 'MANAGER'),
  ('DEMO_MGR_SALES', 'MANAGER')
) AS m(emp_code, role_code)
  ON e.employee_code = m.emp_code
JOIN roles r
  ON r.role_code = m.role_code
WHERE e.employee_code LIKE 'DEMO_%'
  AND e.email LIKE '%@demo.hrms.local'
ON CONFLICT (employee_id, role_id) DO NOTHING;

-- 2. Leave balance (ANNUAL = 12) for DEMO_INACTIVE (INACTIVE users cannot call /auth/log-in)
WITH target_inactive AS (
  SELECT employee_id
  FROM employees
  WHERE employee_code = 'DEMO_INACTIVE'
    AND email LIKE '%@demo.hrms.local'
),
annual_lt AS (
  SELECT leave_type_id
  FROM leave_types
  WHERE type_code = 'ANNUAL'
  LIMIT 1
),
ins_bal AS (
  INSERT INTO leave_balances (
    balance_id, employee_id, leave_type_id, balance_year, allocated_days, used_days, remaining_days
  )
  SELECT
    gen_random_uuid(),
    ti.employee_id,
    lt.leave_type_id,
    EXTRACT(YEAR FROM (now() AT TIME ZONE 'Asia/Ho_Chi_Minh'))::int,
    12.00,
    0.00,
    12.00
  FROM target_inactive ti
  CROSS JOIN annual_lt lt
  WHERE NOT EXISTS (
    SELECT 1
    FROM leave_balances lb
    WHERE lb.employee_id = ti.employee_id
      AND lb.leave_type_id = lt.leave_type_id
      AND lb.balance_year = EXTRACT(YEAR FROM (now() AT TIME ZONE 'Asia/Ho_Chi_Minh'))::int
  )
  RETURNING balance_id, employee_id, allocated_days, balance_year
)
INSERT INTO leave_balance_transactions (
  transaction_id, balance_id, request_id, transaction_type, days_changed, description, created_by, created_at
)
SELECT
  gen_random_uuid(),
  ib.balance_id,
  NULL,
  'ALLOCATION',
  ib.allocated_days,
  'Demo SQL allocation for INACTIVE employee (' || ib.balance_year || ')',
  (SELECT employee_id FROM employees WHERE employee_code = 'EMP_ADMIN' LIMIT 1),
  now()
FROM ins_bal ib;

-- 3. Historical (30 days) + today's morning attendances for active shifted DEMO employees
CREATE TEMP TABLE _demo_att_plan ON COMMIT DROP AS
WITH cfg AS (
  SELECT
    (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS today_vn,
    (SELECT location_id FROM work_locations WHERE location_code = 'LOC_HQ' LIMIT 1) AS loc_id,
    (SELECT policy_id FROM attendance_policies WHERE policy_code = 'POL_DEFAULT' LIMIT 1) AS pol_id
),
workdays AS (
  SELECT
    d::date AS work_date,
    ROW_NUMBER() OVER (ORDER BY d DESC) AS rn
  FROM cfg,
       generate_series(cfg.today_vn - 30, cfg.today_vn - 1, interval '1 day') AS g(d)
  WHERE EXTRACT(ISODOW FROM d) <= 5
),
today_slot AS (
  SELECT cfg.today_vn AS work_date, 0 AS rn
  FROM cfg
  WHERE EXTRACT(ISODOW FROM cfg.today_vn) <= 5
),
all_days AS (
  SELECT work_date, rn FROM workdays
  UNION ALL
  SELECT work_date, rn FROM today_slot
),
demo_shifted AS (
  SELECT DISTINCT ON (e.employee_id)
    e.employee_id,
    e.employee_code,
    esa.shift_id,
    ws.shift_code,
    ws.start_time,
    ws.end_time,
    ws.late_grace_minutes,
    ws.early_leave_grace_minutes
  FROM employees e
  JOIN employee_shift_assignments esa
    ON esa.employee_id = e.employee_id
  JOIN work_shifts ws
    ON ws.shift_id = esa.shift_id
  WHERE e.employee_code LIKE 'DEMO_%'
    AND e.email LIKE '%@demo.hrms.local'
    AND e.status = 'ACTIVE'
    AND e.employee_code <> 'DEMO_NEW'
  ORDER BY e.employee_id, esa.effective_from DESC
),
classified AS (
  SELECT
    ds.*,
    ad.work_date,
    ad.rn,
    cfg.loc_id,
    cfg.pol_id,
    CASE
      -- Approved full-day leave days: omit attendance row
      WHEN ad.rn IN (5, 6) AND ds.employee_code = 'DEMO_IT01' THEN 'SKIP_LEAVE'
      WHEN ad.rn = 7 AND ds.employee_code = 'DEMO_SALES01' THEN 'SKIP_LEAVE'
      WHEN ad.rn = 8 AND ds.employee_code = 'DEMO_SALES02' THEN 'SKIP_LEAVE'
      WHEN ad.rn = 9 AND ds.employee_code = 'DEMO_HR01' THEN 'SKIP_LEAVE'

      -- Today (rn = 0): mix of on-time OPEN, late OPEN, and remaining left unpunched (DEMO_IT03 left for live API punch)
      WHEN ad.rn = 0 AND ds.employee_code IN ('DEMO_HR01', 'DEMO_MGR_IT', 'DEMO_IT01', 'DEMO_SALES02') THEN 'TODAY_OPEN_ONTIME'
      WHEN ad.rn = 0 AND ds.employee_code = 'DEMO_IT02' THEN 'TODAY_OPEN_LATE'
      WHEN ad.rn = 0 THEN 'SKIP_TODAY'

      -- Approved morning half-day leave -> worked afternoon
      WHEN ad.rn = 4 AND ds.employee_code = 'DEMO_IT02' THEN 'HALF_LEAVE_PM'

      -- Half-day worked (morning only)
      WHEN ad.rn = 8 AND ds.employee_code = 'DEMO_IT04' THEN 'HALF_DAY_WORKED'
      WHEN ad.rn = 10 AND ds.employee_code = 'DEMO_SALES03' THEN 'HALF_DAY_WORKED'

      -- Unexcused ABSENT
      WHEN ad.rn = 14 AND ds.employee_code = 'DEMO_IT03' THEN 'ABSENT'
      WHEN ad.rn = 16 AND ds.employee_code = 'DEMO_SALES01' THEN 'ABSENT'
      WHEN ad.rn = 15 AND ds.employee_code = 'DEMO_SALES03' THEN 'ABSENT'

      -- Missing check-out -> REVIEW_REQUIRED (used by adjustment workflows in seed.mjs)
      WHEN ad.rn = 1 AND ds.employee_code = 'DEMO_IT01' THEN 'MISSING_OUT'
      WHEN ad.rn = 2 AND ds.employee_code = 'DEMO_IT02' THEN 'MISSING_OUT'
      WHEN ad.rn = 3 AND ds.employee_code = 'DEMO_IT03' THEN 'MISSING_OUT'
      WHEN ad.rn = 2 AND ds.employee_code = 'DEMO_SALES01' THEN 'MISSING_OUT'

      -- Late arrivals (> 10 min grace)
      WHEN (ds.employee_code = 'DEMO_IT01' AND ad.rn IN (2, 10, 15))
        OR (ds.employee_code = 'DEMO_IT02' AND ad.rn IN (3, 11))
        OR (ds.employee_code = 'DEMO_IT03' AND ad.rn IN (1, 9))
        OR (ds.employee_code = 'DEMO_SALES01' AND ad.rn IN (4, 12))
        OR (ds.employee_code = 'DEMO_SALES02' AND ad.rn IN (5, 13)) THEN 'LATE'

      -- Early leaves (> 10 min grace)
      WHEN (ds.employee_code = 'DEMO_IT04' AND ad.rn IN (3, 12))
        OR (ds.employee_code = 'DEMO_SALES03' AND ad.rn = 6) THEN 'EARLY'

      ELSE 'ONTIME'
    END AS scenario
  FROM demo_shifted ds
  CROSS JOIN all_days ad
  CROSS JOIN cfg
),
timed AS (
  SELECT
    c.*,
    CASE
      WHEN c.scenario IN ('SKIP_LEAVE', 'SKIP_TODAY', 'ABSENT') THEN NULL::timestamptz
      WHEN c.scenario = 'TODAY_OPEN_ONTIME' THEN
        (c.work_date + CASE WHEN c.shift_code = 'DEMO_SANG' THEN time '05:56:00' ELSE time '07:55:00' END) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'TODAY_OPEN_LATE' THEN
        (c.work_date + time '08:28:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'HALF_LEAVE_PM' THEN
        (c.work_date + time '13:00:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'HALF_DAY_WORKED' THEN
        (c.work_date + c.start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'MISSING_OUT' THEN
        (c.work_date + (c.start_time - interval '5 minutes')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'LATE' THEN
        (c.work_date + (c.start_time + CASE
          WHEN c.employee_code = 'DEMO_IT01' THEN interval '25 minutes'
          WHEN c.employee_code = 'DEMO_IT02' THEN interval '32 minutes'
          WHEN c.employee_code = 'DEMO_IT03' THEN interval '18 minutes'
          WHEN c.employee_code = 'DEMO_SALES01' THEN interval '40 minutes'
          ELSE interval '24 minutes'
        END)) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'EARLY' THEN
        (c.work_date + (c.start_time - interval '5 minutes')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      ELSE
        (c.work_date + (c.start_time - interval '6 minutes')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
    END AS ci_ts,
    CASE
      WHEN c.scenario IN ('SKIP_LEAVE', 'SKIP_TODAY', 'ABSENT', 'TODAY_OPEN_ONTIME', 'TODAY_OPEN_LATE', 'MISSING_OUT') THEN NULL::timestamptz
      WHEN c.scenario = 'HALF_LEAVE_PM' THEN
        (c.work_date + time '17:05:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'HALF_DAY_WORKED' THEN
        (c.work_date + (c.start_time + interval '4 hours')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      WHEN c.scenario = 'EARLY' THEN
        (c.work_date + (c.end_time - interval '35 minutes')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
      ELSE
        (c.work_date + (c.end_time + interval '5 minutes')) AT TIME ZONE 'Asia/Ho_Chi_Minh'
    END AS co_ts,
    CASE
      WHEN c.scenario IN ('TODAY_OPEN_ONTIME', 'TODAY_OPEN_LATE') THEN 'OPEN'
      WHEN c.scenario = 'ABSENT' THEN 'ABSENT'
      WHEN c.scenario = 'MISSING_OUT' THEN 'REVIEW_REQUIRED'
      ELSE 'COMPLETED'
    END AS att_status,
    CASE
      WHEN c.scenario = 'HALF_LEAVE_PM' THEN 'Nghỉ phép buổi sáng (đơn APPROVED), làm việc buổi chiều'
      WHEN c.scenario = 'HALF_DAY_WORKED' THEN 'Làm việc nửa buổi sáng'
      WHEN c.scenario = 'ABSENT' THEN 'Vắng mặt không phép'
      WHEN c.scenario = 'MISSING_OUT' THEN 'Thiếu check-out cuối ca, cần gửi điều chỉnh công'
      WHEN c.scenario = 'TODAY_OPEN_LATE' THEN 'Check-in muộn hôm nay, đang trong ca'
      WHEN c.scenario = 'TODAY_OPEN_ONTIME' THEN 'Check-in đúng giờ hôm nay, đang trong ca'
      WHEN c.scenario = 'LATE' THEN 'Đi muộn quá thời gian ân hạn'
      WHEN c.scenario = 'EARLY' THEN 'Về sớm hơn giờ quy định'
      ELSE 'Đúng giờ'
    END AS att_note
  FROM classified c
  WHERE c.scenario NOT IN ('SKIP_LEAVE', 'SKIP_TODAY')
)
SELECT
  gen_random_uuid() AS attendance_id,
  employee_id,
  employee_code,
  shift_id,
  loc_id,
  pol_id,
  work_date,
  ci_ts,
  co_ts,
  CASE
    WHEN ci_ts IS NOT NULL AND co_ts IS NOT NULL
      THEN FLOOR(EXTRACT(EPOCH FROM (co_ts - ci_ts)) / 60)::int
    ELSE 0
  END AS total_work_minutes,
  CASE
    WHEN ci_ts IS NULL OR scenario = 'HALF_LEAVE_PM' THEN 0
    ELSE GREATEST(
      0,
      FLOOR(EXTRACT(EPOCH FROM ((ci_ts AT TIME ZONE 'Asia/Ho_Chi_Minh')::time - start_time)) / 60)::int
      - late_grace_minutes
    )
  END AS late_minutes,
  CASE
    WHEN co_ts IS NULL THEN 0
    ELSE GREATEST(
      0,
      FLOOR(EXTRACT(EPOCH FROM (end_time - (co_ts AT TIME ZONE 'Asia/Ho_Chi_Minh')::time)) / 60)::int
      - early_leave_grace_minutes
    )
  END AS early_leave_minutes,
  att_status,
  att_note
FROM timed;

-- Upsert attendances safely and capture ONLY newly inserted rows so re-runs stay strictly 0-insert idempotent
CREATE TEMP TABLE _inserted_att ON COMMIT DROP AS
WITH ins AS (
  INSERT INTO attendances (
    attendance_id, employee_id, shift_id, location_id, policy_id, work_date,
    first_check_in, last_check_out, total_work_minutes, late_minutes, early_leave_minutes,
    status, note, created_at, updated_at
  )
  SELECT
    attendance_id, employee_id, shift_id, loc_id, pol_id, work_date,
    ci_ts, co_ts, total_work_minutes, late_minutes, early_leave_minutes,
    att_status, att_note,
    COALESCE(ci_ts, (work_date + time '18:00:00') AT TIME ZONE 'Asia/Ho_Chi_Minh'),
    COALESCE(co_ts, ci_ts, (work_date + time '18:00:00') AT TIME ZONE 'Asia/Ho_Chi_Minh')
  FROM _demo_att_plan
  ON CONFLICT (employee_id, shift_id, work_date) DO NOTHING
  RETURNING attendance_id, employee_id, location_id, policy_id, work_date, first_check_in, last_check_out
)
SELECT
  ins.*,
  e.employee_code
FROM ins
JOIN employees e ON e.employee_id = ins.employee_id;

-- 4. Corresponding checkin_attempts (CHECK_IN and CHECK_OUT) for newly inserted DEMO attendances
WITH punch_rows AS (
  SELECT
    attendance_id,
    employee_id,
    location_id,
    policy_id,
    'CHECK_IN'::varchar(20) AS punch_type,
    first_check_in AS punched_at,
    'seed-' || employee_code || '-' || to_char(work_date, 'YYYYMMDD') || '-IN' AS client_request_id
  FROM _inserted_att
  WHERE first_check_in IS NOT NULL

  UNION ALL

  SELECT
    attendance_id,
    employee_id,
    location_id,
    policy_id,
    'CHECK_OUT'::varchar(20) AS punch_type,
    last_check_out AS punched_at,
    'seed-' || employee_code || '-' || to_char(work_date, 'YYYYMMDD') || '-OUT' AS client_request_id
  FROM _inserted_att
  WHERE last_check_out IS NOT NULL
)
INSERT INTO checkin_attempts (
  attempt_id, employee_id, attendance_id, location_id, policy_id,
  punch_type, verification_method, liveness_status,
  latitude, longitude, gps_accuracy_meters, distance_from_location_meters,
  gps_status, result_status, failure_reason, client_request_id, attempted_at, created_at
)
SELECT
  gen_random_uuid(),
  pr.employee_id,
  pr.attendance_id,
  pr.location_id,
  pr.policy_id,
  pr.punch_type,
  'GPS',
  'NOT_RUN',
  10.7758440,
  106.7018230,
  12.50,
  8.40,
  'PASSED',
  'SUCCESS',
  NULL,
  pr.client_request_id,
  pr.punched_at,
  pr.punched_at
FROM punch_rows pr
ON CONFLICT (client_request_id) WHERE client_request_id IS NOT NULL DO NOTHING;

-- 5. Historical FAILED checkin_attempts (OUTSIDE_GEOFENCE & GPS_ACCURACY_EXCEEDED)
WITH cfg AS (
  SELECT
    (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS today_vn,
    (SELECT location_id FROM work_locations WHERE location_code = 'LOC_HQ' LIMIT 1) AS loc_id,
    (SELECT policy_id FROM attendance_policies WHERE policy_code = 'POL_DEFAULT' LIMIT 1) AS pol_id
),
workdays AS (
  SELECT d::date AS work_date, ROW_NUMBER() OVER (ORDER BY d DESC) AS rn
  FROM cfg, generate_series(cfg.today_vn - 30, cfg.today_vn - 1, interval '1 day') AS g(d)
  WHERE EXTRACT(ISODOW FROM d) <= 5
),
fail_specs AS (
  SELECT
    e.employee_id,
    CASE WHEN f.kind = 'OUTSIDE_GEOFENCE' THEN cfg.loc_id ELSE NULL END AS loc_id,
    cfg.pol_id,
    f.lat,
    f.lon,
    f.acc,
    f.dist,
    f.gps_status,
    f.reason,
    'seed-fail-' || e.employee_code || '-' || to_char(w.work_date, 'YYYYMMDD') AS req_id,
    (w.work_date + f.t) AT TIME ZONE 'Asia/Ho_Chi_Minh' AS attempted_at
  FROM (VALUES
    ('DEMO_IT01', 11, 'OUTSIDE_GEOFENCE', 10.7980000::numeric, 106.7220000::numeric, 15.00::numeric, 3310.00::numeric, 'FAILED', time '07:50:00', 'OUTSIDE_GEOFENCE'),
    ('DEMO_SALES02', 10, 'GPS_ACCURACY_EXCEEDED', 10.7758440::numeric, 106.7018230::numeric, 220.00::numeric, NULL::numeric, 'INACCURATE', time '05:52:00', 'GPS_ACCURACY_EXCEEDED')
  ) AS f(emp_code, target_rn, kind, lat, lon, acc, dist, gps_status, t, reason)
  JOIN employees e ON e.employee_code = f.emp_code AND e.email LIKE '%@demo.hrms.local'
  JOIN workdays w ON w.rn = f.target_rn
  CROSS JOIN cfg
)
INSERT INTO checkin_attempts (
  attempt_id, employee_id, attendance_id, location_id, policy_id,
  punch_type, verification_method, liveness_status,
  latitude, longitude, gps_accuracy_meters, distance_from_location_meters,
  gps_status, result_status, failure_reason, client_request_id, attempted_at, created_at
)
SELECT
  gen_random_uuid(),
  fs.employee_id,
  NULL,
  fs.loc_id,
  fs.pol_id,
  'CHECK_IN',
  'GPS',
  'NOT_RUN',
  fs.lat,
  fs.lon,
  fs.acc,
  fs.dist,
  fs.gps_status,
  'FAILED',
  fs.reason,
  fs.req_id,
  fs.attempted_at,
  fs.attempted_at
FROM fail_specs fs
ON CONFLICT (client_request_id) WHERE client_request_id IS NOT NULL DO NOTHING;

-- 6. Corresponding attendance_events for every successful DEMO checkin_attempt
INSERT INTO attendance_events (
  event_id, attendance_id, attempt_id, event_type, event_time, created_at
)
SELECT
  gen_random_uuid(),
  ca.attendance_id,
  ca.attempt_id,
  ca.punch_type,
  ca.attempted_at,
  ca.attempted_at
FROM checkin_attempts ca
JOIN employees e ON e.employee_id = ca.employee_id
WHERE e.employee_code LIKE 'DEMO_%'
  AND e.email LIKE '%@demo.hrms.local'
  AND ca.result_status = 'SUCCESS'
  AND ca.attendance_id IS NOT NULL
ON CONFLICT (attempt_id) DO NOTHING;

-- 7. CCCD identity verification details (V13 fields) for DEMO enterprise accounts
UPDATE employees e
SET
  nationality = 'Việt Nam',
  place_of_origin = v.origin,
  permanent_address = v.perm_addr,
  cccd_issue_date = v.issue_dt,
  cccd_expiry_date = v.expiry_dt,
  identity_verified = TRUE,
  identity_verified_at = now() - interval '15 days',
  identity_verification_method = 'NFC'
FROM (VALUES
  ('DEMO_ADMIN',     'Quận 1, TP. Hồ Chí Minh',      '12 Nguyễn Huệ, Bến Nghé, Quận 1, TP. Hồ Chí Minh',             date '2021-06-15', date '2035-04-12'),
  ('DEMO_HR01',      'Quận 3, TP. Hồ Chí Minh',      '88 Võ Văn Tần, Võ Thị Sáu, Quận 3, TP. Hồ Chí Minh',           date '2022-03-10', date '2036-08-20'),
  ('DEMO_HR02',      'Quận 5, TP. Hồ Chí Minh',      '210 Hồng Bàng, Phường 12, Quận 5, TP. Hồ Chí Minh',            date '2023-01-18', date '2039-05-16'),
  ('DEMO_MGR_IT',    'Bình Thạnh, TP. Hồ Chí Minh',  '45 Điện Biên Phủ, Phường 15, Bình Thạnh, TP. Hồ Chí Minh',     date '2022-05-20', date '2037-02-14'),
  ('DEMO_MGR_SALES', 'TP. Thủ Đức, TP. Hồ Chí Minh', '120 Võ Văn Ngân, Bình Thọ, TP. Thủ Đức, TP. Hồ Chí Minh',      date '2022-09-05', date '2037-09-05'),
  ('DEMO_IT01',      'TP. Biên Hòa, Đồng Nai',       '56 Lý Thường Kiệt, Phường 7, Quận 10, TP. Hồ Chí Minh',        date '2022-07-12', date '2038-01-19'),
  ('DEMO_IT02',      'TP. Mỹ Tho, Tiền Giang',       '19 Cộng Hòa, Phường 4, Tân Bình, TP. Hồ Chí Minh',             date '2023-02-11', date '2038-06-22'),
  ('DEMO_IT03',      'TP. Thuận An, Bình Dương',     '72 Quang Trung, Phường 10, Gò Vấp, TP. Hồ Chí Minh',           date '2022-11-08', date '2038-11-08'),
  ('DEMO_SALES01',   'Quận 7, TP. Hồ Chí Minh',      '34 Nguyễn Thị Thập, Tân Hưng, Quận 7, TP. Hồ Chí Minh',        date '2023-04-25', date '2039-07-25')
) AS v(emp_code, origin, perm_addr, issue_dt, expiry_dt)
WHERE e.employee_code = v.emp_code
  AND e.email LIKE '%@demo.hrms.local';

-- 8. Registered devices for DEMO employees (ACTIVE, LOCKED, REVOKED mix for /devices)
INSERT INTO registered_devices (
  device_id, employee_id, device_name, device_type, device_fingerprint_hash,
  browser_name, operating_system, status, registered_at, last_used_at
)
SELECT
  gen_random_uuid(),
  e.employee_id,
  d.device_name,
  d.device_type,
  d.fp_hash,
  d.browser_name,
  d.os_name,
  d.status,
  now() - (d.days_ago || ' days')::interval,
  now() - (d.last_hours || ' hours')::interval
FROM (VALUES
  ('DEMO_ADMIN',     'MacBook Pro 14 (Admin)',     'DESKTOP', 'demo-fp-admin-mac',     'Chrome 131',        'macOS 15.1',    'ACTIVE',  60, 1),
  ('DEMO_HR01',      'ThinkPad X1 Carbon (HR)',    'DESKTOP', 'demo-fp-hr01-win',      'Microsoft Edge',    'Windows 11',    'ACTIVE',  45, 2),
  ('DEMO_MGR_IT',    'iPhone 15 Pro - Phương Anh', 'MOBILE',  'demo-fp-mgr-it-ios',    'HRMS Mobile 1.0',   'iOS 18.1',      'ACTIVE',  40, 3),
  ('DEMO_IT01',      'Samsung Galaxy S24 - Định',  'MOBILE',  'demo-fp-it01-android',  'HRMS Mobile 1.0',   'Android 15',    'ACTIVE',  35, 5),
  ('DEMO_IT03',      'Xiaomi 14 - Tiệp',           'MOBILE',  'demo-fp-it03-android',  'HRMS Mobile 1.0',   'Android 14',    'ACTIVE',  25, 1),
  ('DEMO_IT04',      'Pixel 7 (Thiết bị tạm khóa)','MOBILE',  'demo-fp-it04-locked',   'HRMS Mobile 1.0',   'Android 14',    'LOCKED',  20, 48),
  ('DEMO_SALES01',   'iPhone 13 (Đã thu hồi)',     'MOBILE',  'demo-fp-sales01-old',   'HRMS Mobile 1.0',   'iOS 17.6',      'REVOKED', 90, 240)
) AS d(emp_code, device_name, device_type, fp_hash, browser_name, os_name, status, days_ago, last_hours)
JOIN employees e ON e.employee_code = d.emp_code AND e.email LIKE '%@demo.hrms.local'
WHERE NOT EXISTS (
  SELECT 1 FROM registered_devices rd WHERE rd.device_fingerprint_hash = d.fp_hash
);

-- 9. Biometric consents, profiles & history for DEMO employees (/biometrics demo)
INSERT INTO biometric_consents (
  consent_id, employee_id, purpose, policy_version, consent_status, consented_at, recorded_at
)
SELECT
  gen_random_uuid(),
  e.employee_id,
  'attendance_checkin',
  '1.0',
  'RECORDED',
  now() - interval '25 days',
  now() - interval '25 days'
FROM employees e
WHERE e.employee_code IN ('DEMO_MGR_IT', 'DEMO_IT01', 'DEMO_IT02', 'DEMO_SALES01', 'DEMO_SALES02')
  AND e.email LIKE '%@demo.hrms.local'
  AND NOT EXISTS (
    SELECT 1 FROM biometric_consents bc WHERE bc.employee_id = e.employee_id
  );

WITH bio_specs AS (
  SELECT
    e.employee_id,
    b.bio_status,
    b.hist_action,
    b.hist_reason,
    (SELECT employee_id FROM employees WHERE employee_code = 'DEMO_HR01' LIMIT 1) AS hr_id
  FROM (VALUES
    ('DEMO_MGR_IT',  'ACTIVE',  'ENROLLED', 'Đăng ký khuôn mặt ban đầu trên ứng dụng di động'),
    ('DEMO_IT01',    'ACTIVE',  'ENROLLED', 'Đăng ký khuôn mặt ban đầu trên ứng dụng di động'),
    ('DEMO_IT02',    'ACTIVE',  'ENROLLED', 'Đăng ký khuôn mặt ban đầu trên ứng dụng di động'),
    ('DEMO_SALES01', 'ACTIVE',  'ENROLLED', 'Đăng ký khuôn mặt ban đầu trên ứng dụng di động'),
    ('DEMO_SALES02', 'REVOKED', 'REVOKED',  'Nhân viên đổi điện thoại, HR thu hồi để đăng ký lại')
  ) AS b(emp_code, bio_status, hist_action, hist_reason)
  JOIN employees e ON e.employee_code = b.emp_code AND e.email LIKE '%@demo.hrms.local'
),
ins_profiles AS (
  INSERT INTO employee_biometric_profiles (
    profile_id, employee_id, embedding_ciphertext, encryption_key_version,
    embedding_dimension, model_version, status, enrolled_at, revoked_at
  )
  SELECT
    gen_random_uuid(),
    bs.employee_id,
    decode('44454D4F5F42494F5F454D42454444494E47', 'hex'),
    'v1',
    128,
    'sface-cosine-v1',
    bs.bio_status,
    now() - interval '20 days',
    CASE WHEN bs.bio_status = 'REVOKED' THEN now() - interval '5 days' ELSE NULL END
  FROM bio_specs bs
  WHERE NOT EXISTS (
    SELECT 1 FROM employee_biometric_profiles ebp WHERE ebp.employee_id = bs.employee_id
  )
  RETURNING profile_id, employee_id, status
)
INSERT INTO biometric_profile_history (
  history_id, profile_id, employee_id, action, performed_by, reason, performed_at
)
SELECT
  gen_random_uuid(),
  ip.profile_id,
  ip.employee_id,
  bs.hist_action,
  CASE WHEN bs.hist_action = 'REVOKED' THEN bs.hr_id ELSE ip.employee_id END,
  bs.hist_reason,
  now() - interval '5 days'
FROM ins_profiles ip
JOIN bio_specs bs ON bs.employee_id = ip.employee_id;

COMMIT;
