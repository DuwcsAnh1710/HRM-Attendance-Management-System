/* global process, fetch, console, URL */
/**
 * Idempotent dev-seed runner for hrms-web against real hrms-api.
 *
 * Safety rules:
 * - Strictly targets local API (localhost / 127.0.0.1) only.
 * - Requires SEED_CONFIRM=yes before any mutation.
 * - Never modifies non-DEMO records; DEMO accounts use DEMO_* employeeCode & @demo.hrms.local email.
 * - Passwords are created exclusively via POST /employees so hrms-api hashes them.
 */

import { execFileSync } from 'node:child_process';
import readline from 'node:readline/promises';

const API_BASE = (process.env.API_BASE || 'http://localhost:8081/api').replace(/\/+$/, '');
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@hrms.local';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Admin@12345';
const DEMO_PASSWORD = process.env.DEMO_PASSWORD || 'Demo@12345';
const PG_CONTAINER = process.env.PG_CONTAINER || 'hrms-postgres';
const PG_USER = process.env.PG_USER || 'hrms_user';
const PG_DB = process.env.PG_DB || 'hrms_db';

const HQ_LAT = 10.775844;
const HQ_LON = 106.701823;

const args = process.argv.slice(2);
const isReset = args.includes('--reset');
const stepArg = args.find((a) => a.startsWith('--step='))?.split('=')[1] || 'auto';

function assertSafeEnvironment() {
  let parsed;
  try {
    parsed = new URL(API_BASE);
  } catch {
    console.error(`[TỪ CHỐI] API_BASE không hợp lệ: ${API_BASE}`);
    process.exit(1);
  }
  const host = parsed.hostname.toLowerCase();
  if (host !== 'localhost' && host !== '127.0.0.1') {
    console.error(
      `[TỪ CHỐI] Chỉ được phép chạy seed trên máy local (localhost / 127.0.0.1). Host hiện tại: ${host}`,
    );
    process.exit(1);
  }
  if (process.env.SEED_CONFIRM !== 'yes') {
    console.error(
      '[TỪ CHỐI] Thiếu biến môi trường SEED_CONFIRM=yes. Hãy đặt SEED_CONFIRM=yes để xác nhận ghi dữ liệu dev.',
    );
    process.exit(1);
  }
}

function getVnDateParts(date = new Date()) {
  const formatted = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(date);
  return formatted; // YYYY-MM-DD
}

function shiftCalendarDate(isoDate, deltaDays) {
  const [y, m, d] = isoDate.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d + deltaDays));
  return {
    iso: dt.toISOString().slice(0, 10),
    dow: dt.getUTCDay(), // 0=Sun..6=Sat
  };
}

function buildWorkdayHelpers(todayIso) {
  const past = [];
  for (let k = 1; k <= 30; k += 1) {
    const item = shiftCalendarDate(todayIso, -k);
    if (item.dow >= 1 && item.dow <= 5) past.push(item.iso);
  }
  const future = [];
  for (let k = 1; k <= 30; k += 1) {
    const item = shiftCalendarDate(todayIso, k);
    if (item.dow >= 1 && item.dow <= 5) future.push(item.iso);
  }
  return {
    todayIso,
    todayIsWorkday: [1, 2, 3, 4, 5].includes(shiftCalendarDate(todayIso, 0).dow),
    pastWorkday: (rn) => {
      const idx = rn - 1;
      if (!past[idx]) throw new Error(`Không tìm thấy ngày làm việc quá khứ rn=${rn}`);
      return past[idx];
    },
    futureWorkday: (fn) => {
      const idx = fn - 1;
      if (!future[idx]) throw new Error(`Không tìm thấy ngày làm việc tương lai fn=${fn}`);
      return future[idx];
    },
  };
}

function vnTimeToIsoUtc(workDate, hhmmss) {
  return new Date(`${workDate}T${hhmmss}+07:00`).toISOString();
}

const DEPARTMENTS = [
  {
    departmentCode: 'DEMO_BOD',
    departmentName: 'Ban Giám đốc',
    description: '[Demo] Khối điều hành cấp cao và quản trị chiến lược doanh nghiệp.',
    managerEmpCode: 'DEMO_ADMIN',
  },
  {
    departmentCode: 'DEMO_HR',
    departmentName: 'Nhân sự',
    description: '[Demo] Bộ phận quản trị nhân sự, tuyển dụng và chính sách lao động.',
    managerEmpCode: 'DEMO_HR01',
  },
  {
    departmentCode: 'DEMO_IT',
    departmentName: 'Công nghệ thông tin',
    description: '[Demo] Khối kỹ thuật phần mềm, hạ tầng và vận hành hệ thống.',
    managerEmpCode: 'DEMO_MGR_IT',
  },
  {
    departmentCode: 'DEMO_SALES',
    departmentName: 'Kinh doanh',
    description: '[Demo] Bộ phận phát triển thị trường và chăm sóc khách hàng.',
    managerEmpCode: 'DEMO_MGR_SALES',
  },
];

const POSITIONS = [
  {
    positionCode: 'DEMO_DIRECTOR',
    positionName: 'Giám đốc điều hành',
    description: '[Demo] Điều hành chung và phê duyệt cấp cao toàn công ty.',
  },
  {
    positionCode: 'DEMO_HR_SPEC',
    positionName: 'Chuyên viên nhân sự',
    description: '[Demo] Phụ trách hồ sơ nhân sự, hợp đồng và chế độ phúc lợi.',
  },
  {
    positionCode: 'DEMO_TEAM_LEAD',
    positionName: 'Trưởng nhóm',
    description: '[Demo] Quản lý nhóm chuyên môn và duyệt công/nghỉ phép.',
  },
  {
    positionCode: 'DEMO_DEV',
    positionName: 'Lập trình viên',
    description: '[Demo] Phát triển sản phẩm phần mềm.',
  },
  {
    positionCode: 'DEMO_SALES_REP',
    positionName: 'Nhân viên kinh doanh',
    description: '[Demo] Tư vấn giải pháp và phát triển khách hàng doanh nghiệp.',
  },
];

const WORK_LOCATIONS = [
  {
    locationCode: 'DEMO_LOC_Q7',
    locationName: 'Chi nhánh Quận 7 - Phú Mỹ Hưng',
    address: '801 Nguyễn Văn Linh, Tân Phú, Quận 7, TP. Hồ Chí Minh',
    latitude: 10.7295,
    longitude: 106.7218,
    status: 'ACTIVE',
  },
  {
    locationCode: 'DEMO_LOC_DN',
    locationName: 'Văn phòng đại diện Đà Nẵng',
    address: '255 Nguyễn Văn Linh, Thanh Khê, TP. Đà Nẵng',
    latitude: 16.0544,
    longitude: 108.2022,
    status: 'INACTIVE',
  },
];

const SHIFTS = [
  {
    shiftCode: 'DEMO_HC',
    shiftName: 'Ca hành chính',
    startTime: '08:00:00',
    endTime: '17:00:00',
    breakMinutes: 60,
    lateGraceMinutes: 10,
    earlyLeaveGraceMinutes: 10,
    isOvernight: false,
  },
  {
    shiftCode: 'DEMO_SANG',
    shiftName: 'Ca sáng',
    startTime: '06:00:00',
    endTime: '14:00:00',
    breakMinutes: 0,
    lateGraceMinutes: 10,
    earlyLeaveGraceMinutes: 10,
    isOvernight: false,
  },
];

function buildDemoEmployees(todayIso) {
  return [
    {
      employeeCode: 'DEMO_ADMIN',
      fullName: 'Lê Đức Anh',
      email: 'admin@demo.hrms.local',
      deptCode: 'DEMO_BOD',
      posCode: 'DEMO_DIRECTOR',
      shiftCode: 'DEMO_HC',
      phone: '0901000001',
      cccdNumber: '079095000001',
      dateOfBirth: '1995-04-12',
      gender: 'MALE',
      address: 'Quận 1, TP. Hồ Chí Minh',
      hireDate: '2025-01-06',
      expectedRoles: ['ADMIN', 'EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_HR01',
      fullName: 'Trần Vĩ Ân',
      email: 'hr@demo.hrms.local',
      deptCode: 'DEMO_HR',
      posCode: 'DEMO_TEAM_LEAD',
      shiftCode: 'DEMO_HC',
      phone: '0901000002',
      cccdNumber: '079096000002',
      dateOfBirth: '1996-08-20',
      gender: 'MALE',
      address: 'Quận 3, TP. Hồ Chí Minh',
      hireDate: '2025-02-10',
      expectedRoles: ['HR', 'EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_HR02',
      fullName: 'Ngô Bảo Châu',
      email: 'hr.staff@demo.hrms.local',
      deptCode: 'DEMO_HR',
      posCode: 'DEMO_HR_SPEC',
      shiftCode: 'DEMO_HC',
      phone: '0901000014',
      cccdNumber: '079099000014',
      dateOfBirth: '1999-05-16',
      gender: 'FEMALE',
      address: 'Quận 5, TP. Hồ Chí Minh',
      hireDate: '2025-04-14',
      expectedRoles: ['HR', 'EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_MGR_IT',
      fullName: 'Nguyễn Thị Phương Anh',
      email: 'manager.it@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_TEAM_LEAD',
      shiftCode: 'DEMO_HC',
      phone: '0901000003',
      cccdNumber: '079097000003',
      dateOfBirth: '1997-02-14',
      gender: 'FEMALE',
      address: 'Quận Bình Thạnh, TP. Hồ Chí Minh',
      hireDate: '2025-03-03',
      expectedRoles: ['MANAGER', 'EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_MGR_SALES',
      fullName: 'Đổ Hoài Anh',
      email: 'manager.sales@demo.hrms.local',
      deptCode: 'DEMO_SALES',
      posCode: 'DEMO_TEAM_LEAD',
      shiftCode: 'DEMO_HC',
      phone: '0901000004',
      cccdNumber: '079097000004',
      dateOfBirth: '1997-09-05',
      gender: 'FEMALE',
      address: 'TP. Thủ Đức, TP. Hồ Chí Minh',
      hireDate: '2025-03-17',
      expectedRoles: ['MANAGER', 'EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_IT01',
      fullName: 'Trần Văn Định',
      email: 'dinh.it@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_DEV',
      shiftCode: 'DEMO_HC',
      phone: '0901000005',
      cccdNumber: '079098000005',
      dateOfBirth: '1998-01-19',
      gender: 'MALE',
      address: 'Quận 10, TP. Hồ Chí Minh',
      hireDate: '2025-05-05',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_IT02',
      fullName: 'Phan Văn Thạnh',
      email: 'thanh.it@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_DEV',
      shiftCode: 'DEMO_HC',
      phone: '0901000006',
      cccdNumber: '079098000006',
      dateOfBirth: '1998-06-22',
      gender: 'MALE',
      address: 'Quận Tân Bình, TP. Hồ Chí Minh',
      hireDate: '2025-06-02',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_IT03',
      fullName: 'Cù Bảo Tiệp',
      email: 'tiep.it@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_DEV',
      shiftCode: 'DEMO_HC',
      phone: '0901000007',
      cccdNumber: '079098000007',
      dateOfBirth: '1998-11-08',
      gender: 'MALE',
      address: 'Quận Gò Vấp, TP. Hồ Chí Minh',
      hireDate: '2025-07-14',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_IT04',
      fullName: 'Trần Minh Nhật',
      email: 'nhat.it@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_DEV',
      shiftCode: 'DEMO_HC',
      phone: '0901000008',
      cccdNumber: '079098000008',
      dateOfBirth: '1999-03-11',
      gender: 'MALE',
      address: 'Quận Phú Nhuận, TP. Hồ Chí Minh',
      hireDate: '2025-08-18',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_SALES01',
      fullName: 'Nguyễn Quốc Bảo',
      email: 'bao.sales@demo.hrms.local',
      deptCode: 'DEMO_SALES',
      posCode: 'DEMO_SALES_REP',
      shiftCode: 'DEMO_HC',
      phone: '0901000009',
      cccdNumber: '079099000009',
      dateOfBirth: '1999-07-25',
      gender: 'MALE',
      address: 'Quận 7, TP. Hồ Chí Minh',
      hireDate: '2025-09-01',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_SALES02',
      fullName: 'Võ Ngọc Lan',
      email: 'lan.sales@demo.hrms.local',
      deptCode: 'DEMO_SALES',
      posCode: 'DEMO_SALES_REP',
      shiftCode: 'DEMO_SANG',
      phone: '0901000010',
      cccdNumber: '079099000010',
      dateOfBirth: '2000-02-14',
      gender: 'FEMALE',
      address: 'Quận 5, TP. Hồ Chí Minh',
      hireDate: '2025-10-06',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_SALES03',
      fullName: 'Lý Thanh Tùng',
      email: 'tung.sales@demo.hrms.local',
      deptCode: 'DEMO_SALES',
      posCode: 'DEMO_SALES_REP',
      shiftCode: 'DEMO_SANG',
      phone: '0901000011',
      cccdNumber: '079099000011',
      dateOfBirth: '2000-09-30',
      gender: 'MALE',
      address: 'Quận 4, TP. Hồ Chí Minh',
      hireDate: '2025-11-03',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
    {
      employeeCode: 'DEMO_INACTIVE',
      fullName: 'Phạm Minh Khôi',
      email: 'inactive@demo.hrms.local',
      deptCode: 'DEMO_SALES',
      posCode: 'DEMO_SALES_REP',
      shiftCode: 'DEMO_HC',
      phone: '0901000012',
      cccdNumber: '079099000012',
      dateOfBirth: '1997-12-01',
      gender: 'MALE',
      address: 'Quận 6, TP. Hồ Chí Minh',
      hireDate: '2025-04-01',
      targetStatus: 'INACTIVE',
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: false, // allocated in history.sql because INACTIVE cannot log in
    },
    {
      employeeCode: 'DEMO_NEW',
      fullName: 'Hoàng Gia Hân',
      email: 'newhire@demo.hrms.local',
      deptCode: 'DEMO_IT',
      posCode: 'DEMO_DEV',
      shiftCode: null, // intentionally unassigned for empty-state testing
      phone: '0901000013',
      cccdNumber: '079099000013',
      dateOfBirth: '2002-05-18',
      gender: 'FEMALE',
      address: 'Quận 11, TP. Hồ Chí Minh',
      hireDate: todayIso,
      expectedRoles: ['EMPLOYEE'],
      allocateLeave: true,
    },
  ];
}

async function apiRequest(method, path, { token = '', body = undefined, allowBusinessError = false } = {}) {
  const res = await fetch(`${API_BASE}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : {};
  } catch {
    throw new Error(`${method} ${path} -> HTTP ${res.status} (non-JSON): ${text.slice(0, 200)}`);
  }
  if (!res.ok || (json.code && json.code !== 1000)) {
    if (allowBusinessError) {
      return { ok: false, status: res.status, code: json?.code, message: json?.message, result: json?.result };
    }
    throw new Error(`${method} ${path} -> HTTP ${res.status} code=${json?.code}: ${json?.message || text}`);
  }
  return { ok: true, status: res.status, code: json.code || 1000, result: json.result };
}

async function login(username, password) {
  const res = await apiRequest('POST', '/auth/log-in', {
    body: { username, password },
  });
  return res.result.token;
}

function runPsql(sql) {
  return execFileSync(
    'docker',
    ['exec', '-i', PG_CONTAINER, 'psql', '-U', PG_USER, '-d', PG_DB, '-v', 'ON_ERROR_STOP=1'],
    { input: sql, encoding: 'utf8' },
  );
}

async function handleReset() {
  console.log('=== KIỂM TRA DỮ LIỆU DEMO SẼ XÓA (--reset) ===');
  const countSql = `
WITH demo_emps AS (
  SELECT employee_id FROM employees
  WHERE employee_code LIKE 'DEMO_%' AND email LIKE '%@demo.hrms.local'
),
demo_shifts AS (
  SELECT shift_id FROM work_shifts WHERE shift_code LIKE 'DEMO_%'
),
demo_assign AS (
  SELECT assignment_id FROM employee_shift_assignments WHERE employee_id IN (SELECT employee_id FROM demo_emps)
),
demo_att AS (
  SELECT attendance_id FROM attendances WHERE employee_id IN (SELECT employee_id FROM demo_emps)
),
demo_adj AS (
  SELECT adjustment_id FROM attendance_adjustments WHERE employee_id IN (SELECT employee_id FROM demo_emps)
),
demo_lr AS (
  SELECT request_id FROM leave_requests WHERE employee_id IN (SELECT employee_id FROM demo_emps)
),
demo_lb AS (
  SELECT balance_id FROM leave_balances WHERE employee_id IN (SELECT employee_id FROM demo_emps)
)
SELECT table_name, cnt FROM (
  SELECT 1 AS ord, 'attendance_adjustment_approvals' AS table_name, COUNT(*) AS cnt FROM attendance_adjustment_approvals WHERE adjustment_id IN (SELECT adjustment_id FROM demo_adj)
  UNION ALL SELECT 2, 'attendance_adjustments', COUNT(*) FROM demo_adj
  UNION ALL SELECT 3, 'attendance_events', COUNT(*) FROM attendance_events WHERE attendance_id IN (SELECT attendance_id FROM demo_att)
  UNION ALL SELECT 4, 'checkin_attempts', COUNT(*) FROM checkin_attempts WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 5, 'attendances', COUNT(*) FROM demo_att
  UNION ALL SELECT 6, 'leave_approvals', COUNT(*) FROM leave_approvals WHERE request_id IN (SELECT request_id FROM demo_lr)
  UNION ALL SELECT 7, 'leave_balance_transactions', COUNT(*) FROM leave_balance_transactions WHERE balance_id IN (SELECT balance_id FROM demo_lb)
  UNION ALL SELECT 8, 'leave_balances', COUNT(*) FROM demo_lb
  UNION ALL SELECT 9, 'leave_requests', COUNT(*) FROM demo_lr
  UNION ALL SELECT 10, 'shift_assignment_days', COUNT(*) FROM shift_assignment_days WHERE assignment_id IN (SELECT assignment_id FROM demo_assign)
  UNION ALL SELECT 11, 'employee_shift_assignments', COUNT(*) FROM demo_assign
  UNION ALL SELECT 12, 'biometric_profile_history', COUNT(*) FROM biometric_profile_history WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 13, 'employee_biometric_profiles', COUNT(*) FROM employee_biometric_profiles WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 14, 'biometric_consents', COUNT(*) FROM biometric_consents WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 15, 'registered_devices', COUNT(*) FROM registered_devices WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 16, 'notifications', COUNT(*) FROM notifications WHERE recipient_employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 17, 'refresh_tokens', COUNT(*) FROM refresh_tokens WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 18, 'employee_roles', COUNT(*) FROM employee_roles WHERE employee_id IN (SELECT employee_id FROM demo_emps)
  UNION ALL SELECT 19, 'employees (DEMO_*)', COUNT(*) FROM demo_emps
  UNION ALL SELECT 20, 'work_shifts (DEMO_*)', COUNT(*) FROM demo_shifts
  UNION ALL SELECT 21, 'attendance_policies (DEMO_*)', COUNT(*) FROM attendance_policies WHERE policy_code LIKE 'DEMO_%'
  UNION ALL SELECT 22, 'work_locations (DEMO_*)', COUNT(*) FROM work_locations WHERE location_code LIKE 'DEMO_%'
  UNION ALL SELECT 23, 'departments (DEMO_*)', COUNT(*) FROM departments WHERE department_code LIKE 'DEMO_%'
  UNION ALL SELECT 24, 'positions (DEMO_*)', COUNT(*) FROM positions WHERE position_code LIKE 'DEMO_%'
) t ORDER BY ord;
`;
  console.log(runPsql(countSql));

  const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
  const answer = await rl.question('Nhập chính xác "YES" để xóa toàn bộ dữ liệu DEMO ở trên (không ảnh hưởng admin/dữ liệu gốc): ');
  rl.close();
  if (answer.trim() !== 'YES') {
    console.log('Đã hủy --reset. Không có dòng nào bị xóa.');
    return;
  }

  const deleteSql = `
BEGIN;
CREATE TEMP TABLE _demo_emps ON COMMIT DROP AS
  SELECT employee_id FROM employees
  WHERE employee_code LIKE 'DEMO_%' AND email LIKE '%@demo.hrms.local';

DELETE FROM attendance_adjustment_approvals
WHERE adjustment_id IN (SELECT adjustment_id FROM attendance_adjustments WHERE employee_id IN (SELECT employee_id FROM _demo_emps));

DELETE FROM attendance_adjustments
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM attendance_events
WHERE attendance_id IN (SELECT attendance_id FROM attendances WHERE employee_id IN (SELECT employee_id FROM _demo_emps));

DELETE FROM checkin_attempts
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM attendances
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM leave_approvals
WHERE request_id IN (SELECT request_id FROM leave_requests WHERE employee_id IN (SELECT employee_id FROM _demo_emps));

DELETE FROM leave_balance_transactions
WHERE balance_id IN (SELECT balance_id FROM leave_balances WHERE employee_id IN (SELECT employee_id FROM _demo_emps));

DELETE FROM leave_balances
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM leave_requests
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM shift_assignment_days
WHERE assignment_id IN (SELECT assignment_id FROM employee_shift_assignments WHERE employee_id IN (SELECT employee_id FROM _demo_emps));

DELETE FROM employee_shift_assignments
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM biometric_profile_history
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM employee_biometric_profiles
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM biometric_consents
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM registered_devices
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM notifications
WHERE recipient_employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM password_reset_tokens
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM refresh_tokens
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM admin_audit_logs
WHERE actor_employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM employee_roles
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM employees
WHERE employee_id IN (SELECT employee_id FROM _demo_emps);

DELETE FROM attendance_policy_locations
WHERE policy_id IN (SELECT policy_id FROM attendance_policies WHERE policy_code LIKE 'DEMO_%')
   OR location_id IN (SELECT location_id FROM work_locations WHERE location_code LIKE 'DEMO_%');

DELETE FROM attendance_policies WHERE policy_code LIKE 'DEMO_%';
DELETE FROM work_locations WHERE location_code LIKE 'DEMO_%';
DELETE FROM work_shifts WHERE shift_code LIKE 'DEMO_%';
DELETE FROM departments WHERE department_code LIKE 'DEMO_%';
DELETE FROM positions WHERE position_code LIKE 'DEMO_%';
COMMIT;
`;
  console.log(runPsql(deleteSql));
  console.log('Đã xóa sạch toàn bộ dữ liệu DEMO.');
}

async function runSetup(adminToken, demoEmployees, currentYear) {
  console.log('\n--- GIAI ĐOẠN SETUP (REST API) ---');

  // 0. Ensure HR role has LEAVE_BALANCE_MANAGE & DEVICE_WRITE permissions via Admin RBAC API
  const roles = (await apiRequest('GET', '/rbac/roles', { token: adminToken })).result || [];
  const hrRole = roles.find((r) => r.roleCode === 'HR');
  if (hrRole) {
    const requiredPerms = ['LEAVE_BALANCE_MANAGE', 'DEVICE_WRITE'];
    const currentPerms = new Set(hrRole.permissions || []);
    const missing = requiredPerms.filter((p) => !currentPerms.has(p));
    if (missing.length > 0) {
      const merged = Array.from(new Set([...currentPerms, ...requiredPerms]));
      await apiRequest('PUT', `/roles/${hrRole.roleId}/permissions`, {
        token: adminToken,
        body: { permissionCodes: merged },
      });
      console.log(`  [rbac] Đã cấp thêm quyền cho role HR: ${missing.join(', ')}`);
    } else {
      console.log('  [skip] Role HR đã có đủ LEAVE_BALANCE_MANAGE & DEVICE_WRITE.');
    }
  }

  // 1. Departments
  const existingDepts = (await apiRequest('GET', '/departments?page=0&size=200', { token: adminToken })).result.content || [];
  const deptByCode = new Map(existingDepts.map((d) => [d.departmentCode, d]));
  const deptByName = new Map(existingDepts.map((d) => [d.departmentName.toLowerCase(), d]));
  for (const d of DEPARTMENTS) {
    const body = {
      departmentCode: d.departmentCode,
      departmentName: d.departmentName,
      description: d.description,
    };
    const found = deptByCode.get(d.departmentCode) || deptByName.get(d.departmentName.toLowerCase());
    if (found) {
      deptByCode.set(d.departmentCode, found);
      console.log(`  [skip] Phòng ban đã tồn tại: ${found.departmentCode} (${found.departmentName})`);
    } else {
      const created = (await apiRequest('POST', '/departments', { token: adminToken, body })).result;
      deptByCode.set(d.departmentCode, created);
      console.log(`  [create] Phòng ban: ${created.departmentCode} (${created.departmentName})`);
    }
  }

  // 2. Positions
  const existingPos = (await apiRequest('GET', '/positions?page=0&size=200', { token: adminToken })).result.content || [];
  const posByCode = new Map(existingPos.map((p) => [p.positionCode, p]));
  const posByName = new Map(existingPos.map((p) => [p.positionName.toLowerCase(), p]));
  for (const p of POSITIONS) {
    const found = posByCode.get(p.positionCode) || posByName.get(p.positionName.toLowerCase());
    if (found) {
      posByCode.set(p.positionCode, found);
      console.log(`  [skip] Chức vụ đã tồn tại: ${found.positionCode} (${found.positionName})`);
    } else {
      const created = (await apiRequest('POST', '/positions', { token: adminToken, body: p })).result;
      posByCode.set(p.positionCode, created);
      console.log(`  [create] Chức vụ: ${created.positionCode} (${created.positionName})`);
    }
  }

  // 3. Employees
  const existingEmps = (await apiRequest('GET', '/employees?page=0&size=500', { token: adminToken })).result.content || [];
  const empByCode = new Map(existingEmps.map((e) => [e.employeeCode, e]));
  const empByEmail = new Map(existingEmps.map((e) => [e.email.toLowerCase(), e]));

  for (const spec of demoEmployees) {
    let emp = empByCode.get(spec.employeeCode) || empByEmail.get(spec.email.toLowerCase());
    const targetDeptId = deptByCode.get(spec.deptCode)?.departmentId;
    const targetPosId = posByCode.get(spec.posCode)?.positionId;
    if (emp) {
      if (emp.departmentId !== targetDeptId || emp.positionId !== targetPosId) {
        emp = (
          await apiRequest('PUT', `/employees/${emp.employeeId}`, {
            token: adminToken,
            body: {
              departmentId: targetDeptId,
              positionId: targetPosId,
              fullName: spec.fullName,
              email: spec.email,
              phone: spec.phone,
              cccdNumber: spec.cccdNumber,
              dateOfBirth: spec.dateOfBirth,
              gender: spec.gender,
              address: spec.address,
            },
          })
        ).result;
        console.log(`  [update] Đồng bộ phòng ban/chức vụ: ${emp.employeeCode} -> ${spec.deptCode}/${spec.posCode}`);
      } else {
        console.log(`  [skip] Nhân viên đã tồn tại: ${emp.employeeCode} (${emp.email})`);
      }
      empByCode.set(spec.employeeCode, emp);
    } else {
      emp = (
        await apiRequest('POST', '/employees', {
          token: adminToken,
          body: {
            departmentId: targetDeptId,
            positionId: targetPosId,
            employeeCode: spec.employeeCode,
            fullName: spec.fullName,
            email: spec.email,
            password: DEMO_PASSWORD,
            phone: spec.phone,
            cccdNumber: spec.cccdNumber,
            dateOfBirth: spec.dateOfBirth,
            gender: spec.gender,
            address: spec.address,
            hireDate: spec.hireDate,
          },
        })
      ).result;
      empByCode.set(spec.employeeCode, emp);
      console.log(`  [create] Nhân viên: ${emp.employeeCode} — ${emp.fullName} (${emp.email})`);
    }

    if (spec.targetStatus === 'INACTIVE' && emp.status !== 'INACTIVE') {
      emp = (
        await apiRequest('PATCH', `/employees/${emp.employeeId}/status?status=INACTIVE`, {
          token: adminToken,
        })
      ).result;
      empByCode.set(spec.employeeCode, emp);
      console.log(`  [update] Khóa tài khoản ${emp.employeeCode} -> INACTIVE`);
    }
  }

  // 3b. Assign Manager to each DEMO department
  for (const d of DEPARTMENTS) {
    const dept = deptByCode.get(d.departmentCode);
    const mgr = empByCode.get(d.managerEmpCode);
    if (!dept || !mgr) continue;
    if (dept.managerId === mgr.employeeId) {
      console.log(`  [skip] Phòng ${d.departmentCode} đã có Manager ${d.managerEmpCode}`);
      continue;
    }
    const updatedDept = (
      await apiRequest('PUT', `/departments/${dept.departmentId}`, {
        token: adminToken,
        body: {
          departmentCode: d.departmentCode,
          departmentName: d.departmentName,
          description: d.description,
          managerId: mgr.employeeId,
        },
      })
    ).result;
    deptByCode.set(d.departmentCode, updatedDept);
    console.log(`  [manager] Gán Manager ${mgr.fullName} (${d.managerEmpCode}) -> phòng ${d.departmentCode}`);
  }

  // 3c. Extra Work Locations & Attendance Policy for Admin Screens
  const existingLocs = (await apiRequest('GET', '/work-locations?page=0&size=100', { token: adminToken })).result?.content || [];
  const locByCode = new Map(existingLocs.map((l) => [l.locationCode, l]));
  for (const loc of WORK_LOCATIONS) {
    if (locByCode.has(loc.locationCode)) {
      console.log(`  [skip] Địa điểm đã tồn tại: ${loc.locationCode}`);
    } else {
      const created = (await apiRequest('POST', '/work-locations', { token: adminToken, body: loc })).result;
      locByCode.set(loc.locationCode, created);
      console.log(`  [create] Địa điểm: ${created.locationCode} (${created.locationName})`);
    }
  }

  const existingPols = (await apiRequest('GET', '/attendance-policies?page=0&size=100', { token: adminToken })).result?.content || [];
  const polByCode = new Map(existingPols.map((p) => [p.policyCode, p]));
  if (polByCode.has('DEMO_POL_STRICT')) {
    console.log('  [skip] Chính sách chấm công đã tồn tại: DEMO_POL_STRICT');
  } else {
    const hqLoc = locByCode.get('LOC_HQ');
    const q7Loc = locByCode.get('DEMO_LOC_Q7');
    const geofences = [
      ...(hqLoc ? [{ locationId: hqLoc.locationId, allowedRadiusMeters: 200 }] : []),
      ...(q7Loc ? [{ locationId: q7Loc.locationId, allowedRadiusMeters: 150 }] : []),
    ];
    await apiRequest('POST', '/attendance-policies', {
      token: adminToken,
      body: {
        policyCode: 'DEMO_POL_STRICT',
        policyName: 'Chính sách nâng cao - Khuôn mặt & GPS 50m',
        requireFace: true,
        requireLiveness: false,
        requireGps: true,
        maxGpsAccuracyMeters: 50,
        faceMatchThreshold: 0.363,
        effectiveFrom: '2026-01-01',
        effectiveTo: null,
        status: 'INACTIVE',
        locations: geofences,
      },
    });
    console.log('  [create] Chính sách: DEMO_POL_STRICT (INACTIVE — để giữ POL_DEFAULT mặc định cho web check-in)');
  }

  // 4. Shifts
  const existingShifts = (await apiRequest('GET', '/shifts?page=0&size=200', { token: adminToken })).result.content || [];
  const shiftByCode = new Map(existingShifts.map((s) => [s.shiftCode, s]));
  for (const s of SHIFTS) {
    const found = shiftByCode.get(s.shiftCode);
    if (found) {
      shiftByCode.set(s.shiftCode, found);
      console.log(`  [skip] Ca làm việc đã tồn tại: ${found.shiftCode} (${found.shiftName})`);
    } else {
      const created = (await apiRequest('POST', '/shifts', { token: adminToken, body: s })).result;
      shiftByCode.set(s.shiftCode, created);
      console.log(`  [create] Ca làm việc: ${created.shiftCode} (${created.shiftName})`);
    }
  }

  // 5. Shift assignments (Mon-Fri = [1,2,3,4,5])
  for (const spec of demoEmployees) {
    if (!spec.shiftCode) {
      console.log(`  [skip] ${spec.employeeCode} (${spec.fullName}): không gán ca (test empty state)`);
      continue;
    }
    const emp = empByCode.get(spec.employeeCode);
    const shift = shiftByCode.get(spec.shiftCode);
    const existingAssign = (
      await apiRequest('GET', `/shift-assignments?employeeId=${emp.employeeId}`, { token: adminToken })
    ).result;
    if (existingAssign && existingAssign.length > 0) {
      console.log(`  [skip] Đã gán ca cho ${spec.employeeCode}`);
    } else {
      await apiRequest('POST', '/shift-assignments', {
        token: adminToken,
        body: {
          employeeId: emp.employeeId,
          shiftId: shift.shiftId,
          effectiveFrom: spec.hireDate,
          effectiveTo: null,
          daysOfWeek: [1, 2, 3, 4, 5],
        },
      });
      console.log(`  [assign] Gán ${spec.shiftCode} -> ${spec.employeeCode} (từ ${spec.hireDate}, T2–T6)`);
    }
  }

  // 6. Leave types & leave balances allocation (via API)
  const leaveTypes = (await apiRequest('GET', '/leave-types', { token: adminToken })).result;
  const ltByCode = new Map(leaveTypes.map((lt) => [lt.typeCode, lt]));
  const quotaPlan = [
    { typeCode: 'ANNUAL', days: 12 },
    { typeCode: 'SICK', days: 5 },
    { typeCode: 'MARRIAGE', days: 3 },
    { typeCode: 'UNPAID', days: 10 },
  ];

  for (const spec of demoEmployees) {
    if (!spec.allocateLeave) continue;
    const emp = empByCode.get(spec.employeeCode);
    const empToken = await login(spec.email, DEMO_PASSWORD);
    const balRes = (
      await apiRequest('GET', `/leave-balances?year=${currentYear}`, { token: empToken })
    ).result;
    const existingCodes = new Set((balRes?.entries || []).map((e) => e.typeCode));

    for (const q of quotaPlan) {
      if (existingCodes.has(q.typeCode)) {
        continue;
      }
      const lt = ltByCode.get(q.typeCode);
      if (!lt) continue;
      await apiRequest(
        'POST',
        `/leave-balances/allocate?employeeId=${emp.employeeId}&leaveTypeId=${lt.leaveTypeId}&year=${currentYear}&days=${q.days}`,
        { token: adminToken },
      );
      console.log(`  [balance] Cấp ${q.days} ngày ${q.typeCode} (${currentYear}) -> ${spec.employeeCode}`);
    }
  }

  return { deptByCode, posByCode, empByCode, shiftByCode, ltByCode };
}

async function ensureLeaveRequest(empToken, approverToken, ltId, spec) {
  const myReqs = (await apiRequest('GET', '/leave-requests/my', { token: empToken })).result || [];
  let lr = myReqs.find(
    (r) => r.leaveTypeId === ltId && r.startDate === spec.startDate && r.endDate === spec.endDate,
  );

  if (!lr) {
    lr = (
      await apiRequest('POST', '/leave-requests', {
        token: empToken,
        body: {
          leaveTypeId: ltId,
          startDate: spec.startDate,
          endDate: spec.endDate,
          startPeriod: spec.startPeriod || 'FULL_DAY',
          endPeriod: spec.endPeriod || 'FULL_DAY',
          reason: spec.reason,
        },
      })
    ).result;
    console.log(`  [leave:create] ${spec.empCode} ${spec.startDate}..${spec.endDate} (${spec.targetStatus})`);
  } else {
    console.log(`  [leave:skip] ${spec.empCode} ${spec.startDate}..${spec.endDate} (status=${lr.status})`);
  }

  if (spec.targetStatus === 'APPROVED' && lr.status === 'PENDING') {
    lr = (
      await apiRequest('POST', `/leave-requests/${lr.requestId}/decision`, {
        token: approverToken,
        body: { decision: 'APPROVED', comments: spec.comment || 'Đã phê duyệt theo kế hoạch.' },
      })
    ).result;
    console.log(`    -> APPROVED bởi ${spec.approverCode}`);
  } else if (spec.targetStatus === 'REJECTED' && lr.status === 'PENDING') {
    lr = (
      await apiRequest('POST', `/leave-requests/${lr.requestId}/decision`, {
        token: approverToken,
        body: { decision: 'REJECTED', comments: spec.comment || 'Không đủ nhân sự thay thế trong kỳ.' },
      })
    ).result;
    console.log(`    -> REJECTED bởi ${spec.approverCode}`);
  } else if (spec.targetStatus === 'CANCELLED' && lr.status === 'PENDING') {
    lr = (
      await apiRequest('POST', `/leave-requests/${lr.requestId}/cancel`, {
        token: empToken,
      })
    ).result;
    console.log(`    -> CANCELLED bởi ${spec.empCode}`);
  }
  return lr;
}

async function ensureAdjustment(empToken, approverToken, spec) {
  const history = (
    await apiRequest('GET', `/attendance/history?from=${spec.workDate}&to=${spec.workDate}`, { token: empToken })
  ).result;
  const att = history?.[0];
  if (!att) {
    throw new Error(
      `Không tìm thấy bản ghi attendances ngày ${spec.workDate} cho ${spec.empCode}. Hãy chạy history.sql trước khi chạy workflows.`,
    );
  }

  const myAdj = (await apiRequest('GET', '/attendance-adjustments/my', { token: empToken })).result || [];
  let adj = myAdj.find((a) => a.attendanceId === att.attendanceId);
  if (!adj) {
    adj = (
      await apiRequest('POST', '/attendance-adjustments', {
        token: empToken,
        body: {
          attendanceId: att.attendanceId,
          requestedCheckIn: spec.requestedCheckIn || null,
          requestedCheckOut: spec.requestedCheckOut || null,
          reason: spec.reason,
        },
      })
    ).result;
    console.log(`  [adj:create] ${spec.empCode} ngày ${spec.workDate} (${spec.targetStatus})`);
  } else {
    console.log(`  [adj:skip] ${spec.empCode} ngày ${spec.workDate} (status=${adj.status})`);
  }

  if (spec.targetStatus === 'APPROVED' && adj.status === 'PENDING') {
    adj = (
      await apiRequest('POST', `/attendance-adjustments/${adj.adjustmentId}/decision`, {
        token: approverToken,
        body: { decision: 'APPROVED', comments: spec.comment || 'Đã xác nhận giờ ra thực tế.' },
      })
    ).result;
    console.log(`    -> APPROVED bởi ${spec.approverCode}`);
  } else if (spec.targetStatus === 'REJECTED' && adj.status === 'PENDING') {
    adj = (
      await apiRequest('POST', `/attendance-adjustments/${adj.adjustmentId}/decision`, {
        token: approverToken,
        body: { decision: 'REJECTED', comments: spec.comment || 'Chưa khớp nhật ký ra vào cổng.' },
      })
    ).result;
    console.log(`    -> REJECTED bởi ${spec.approverCode}`);
  }
  return adj;
}

async function runWorkflows(adminToken, demoEmployees, dates) {
  console.log('\n--- GIAI ĐOẠN WORKFLOWS (REST API: Leave, Adjustments, Today Punch) ---');

  const leaveTypes = (await apiRequest('GET', '/leave-types', { token: adminToken })).result;
  const ltByCode = new Map(leaveTypes.map((lt) => [lt.typeCode, lt.leaveTypeId]));

  // Cache fresh tokens for all active DEMO employees
  const tokens = new Map();
  for (const spec of demoEmployees) {
    if (spec.targetStatus === 'INACTIVE') continue;
    tokens.set(spec.employeeCode, await login(spec.email, DEMO_PASSWORD));
  }

  // Verify Manager role exists before proceeding with approvals
  const mgrProfile = (await apiRequest('GET', '/auth/me', { token: tokens.get('DEMO_MGR_IT') })).result;
  if (!(mgrProfile.roles || []).includes('MANAGER')) {
    throw new Error(
      'DEMO_MGR_IT chưa có role MANAGER. Hãy chạy history.sql trước rồi mới chạy --step=workflows.',
    );
  }

  // 1. Leave requests (5 APPROVED past, 5 PENDING future, 1 REJECTED future, 1 CANCELLED future)
  const leavePlan = [
    // APPROVED (khớp với history.sql để ngày nghỉ cả ngày không chấm công, ngày nửa buổi chấm công chiều)
    {
      empCode: 'DEMO_IT01',
      approverCode: 'DEMO_MGR_IT',
      typeCode: 'ANNUAL',
      startDate: dates.pastWorkday(6),
      endDate: dates.pastWorkday(5),
      reason: '[Demo] Nghỉ phép năm giải quyết việc gia đình',
      targetStatus: 'APPROVED',
      comment: 'Đã bàn giao task sprint trước khi nghỉ.',
    },
    {
      empCode: 'DEMO_IT02',
      approverCode: 'DEMO_MGR_IT',
      typeCode: 'ANNUAL',
      startDate: dates.pastWorkday(4),
      endDate: dates.pastWorkday(4),
      startPeriod: 'MORNING',
      endPeriod: 'MORNING',
      reason: '[Demo] Nghỉ phép buổi sáng khám sức khỏe định kỳ',
      targetStatus: 'APPROVED',
      comment: 'Đồng ý nghỉ sáng, chiều làm việc bình thường.',
    },
    {
      empCode: 'DEMO_SALES01',
      approverCode: 'DEMO_MGR_SALES',
      typeCode: 'SICK',
      startDate: dates.pastWorkday(7),
      endDate: dates.pastWorkday(7),
      reason: '[Demo] Nghỉ ốm có giấy khám bệnh',
      targetStatus: 'APPROVED',
      comment: 'Chấp thuận nghỉ ốm.',
    },
    {
      empCode: 'DEMO_SALES02',
      approverCode: 'DEMO_MGR_SALES',
      typeCode: 'ANNUAL',
      startDate: dates.pastWorkday(8),
      endDate: dates.pastWorkday(8),
      reason: '[Demo] Nghỉ phép năm có kế hoạch trước',
      targetStatus: 'APPROVED',
      comment: 'Đã sắp xếp người trực thay.',
    },
    {
      empCode: 'DEMO_HR01',
      approverCode: 'DEMO_ADMIN',
      typeCode: 'ANNUAL',
      startDate: dates.pastWorkday(9),
      endDate: dates.pastWorkday(9),
      reason: '[Demo] Nghỉ phép năm hoàn tất thủ tục cá nhân',
      targetStatus: 'APPROVED',
      comment: 'Admin phê duyệt.',
    },
    // PENDING (gồm 1 đơn của Manager IT để test chặn tự duyệt + 1 đơn nửa buổi)
    {
      empCode: 'DEMO_MGR_IT',
      approverCode: 'DEMO_ADMIN',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(3),
      endDate: dates.futureWorkday(3),
      reason: '[Demo] Đơn nghỉ của Manager IT (test chặn tự duyệt trên UI)',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_IT01',
      approverCode: 'DEMO_MGR_IT',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(2),
      endDate: dates.futureWorkday(2),
      startPeriod: 'MORNING',
      endPeriod: 'MORNING',
      reason: '[Demo] Xin nghỉ nửa buổi sáng đưa người thân đi tái khám',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_IT04',
      approverCode: 'DEMO_MGR_IT',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(4),
      endDate: dates.futureWorkday(5),
      reason: '[Demo] Nghỉ phép năm về quê',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_SALES02',
      approverCode: 'DEMO_MGR_SALES',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(3),
      endDate: dates.futureWorkday(3),
      reason: '[Demo] Xin nghỉ phép xử lý công việc riêng',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_SALES03',
      approverCode: 'DEMO_MGR_SALES',
      typeCode: 'UNPAID',
      startDate: dates.futureWorkday(6),
      endDate: dates.futureWorkday(6),
      reason: '[Demo] Xin nghỉ không lương 1 ngày',
      targetStatus: 'PENDING',
    },
    // REJECTED
    {
      empCode: 'DEMO_IT03',
      approverCode: 'DEMO_MGR_IT',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(8),
      endDate: dates.futureWorkday(9),
      reason: '[Demo] Xin nghỉ 2 ngày sát lịch release',
      targetStatus: 'REJECTED',
      comment: 'Trùng ngày triển khai bản phát hành, vui lòng dời lịch.',
    },
    // CANCELLED
    {
      empCode: 'DEMO_SALES01',
      approverCode: 'DEMO_MGR_SALES',
      typeCode: 'ANNUAL',
      startDate: dates.futureWorkday(10),
      endDate: dates.futureWorkday(10),
      reason: '[Demo] Đơn nghỉ phép đã chủ động hủy',
      targetStatus: 'CANCELLED',
    },
  ];

  for (const item of leavePlan) {
    await ensureLeaveRequest(
      tokens.get(item.empCode),
      tokens.get(item.approverCode),
      ltByCode.get(item.typeCode),
      item,
    );
  }

  // 2. Attendance adjustments (2 PENDING, 1 APPROVED, 1 REJECTED)
  const adjPlan = [
    {
      empCode: 'DEMO_IT01',
      approverCode: 'DEMO_MGR_IT',
      workDate: dates.pastWorkday(1),
      requestedCheckIn: vnTimeToIsoUtc(dates.pastWorkday(1), '07:55:00'),
      requestedCheckOut: vnTimeToIsoUtc(dates.pastWorkday(1), '17:05:00'),
      reason: '[Demo] Quên check-out cuối ngày do họp gấp ngoài văn phòng.',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_IT02',
      approverCode: 'DEMO_MGR_IT',
      workDate: dates.pastWorkday(2),
      requestedCheckIn: vnTimeToIsoUtc(dates.pastWorkday(2), '07:56:00'),
      requestedCheckOut: vnTimeToIsoUtc(dates.pastWorkday(2), '17:10:00'),
      reason: '[Demo] Thiết bị hết pin lúc ra về nên thiếu giờ check-out.',
      targetStatus: 'PENDING',
    },
    {
      empCode: 'DEMO_IT03',
      approverCode: 'DEMO_MGR_IT',
      workDate: dates.pastWorkday(3),
      requestedCheckIn: vnTimeToIsoUtc(dates.pastWorkday(3), '07:55:00'),
      requestedCheckOut: vnTimeToIsoUtc(dates.pastWorkday(3), '17:15:00'),
      reason: '[Demo] Bổ sung giờ check-out ngày làm việc tại văn phòng.',
      targetStatus: 'APPROVED',
      comment: 'Đã đối chiếu camera sảnh, xác nhận về lúc 17:15.',
    },
    {
      empCode: 'DEMO_SALES01',
      approverCode: 'DEMO_MGR_SALES',
      workDate: dates.pastWorkday(2),
      requestedCheckIn: vnTimeToIsoUtc(dates.pastWorkday(2), '07:58:00'),
      requestedCheckOut: vnTimeToIsoUtc(dates.pastWorkday(2), '17:00:00'),
      reason: '[Demo] Đề nghị ghi nhận check-out lúc 17:00.',
      targetStatus: 'REJECTED',
      comment: 'Chưa có xác nhận gặp khách hàng buổi chiều.',
    },
  ];

  for (const adj of adjPlan) {
    await ensureAdjustment(tokens.get(adj.empCode), tokens.get(adj.approverCode), adj);
  }

  // 3. Today's live check-in & failed GPS attempts via real API (on workdays)
  if (!dates.todayIsWorkday) {
    console.log(`  [today] Hôm nay (${dates.todayIso}) là cuối tuần nên bỏ qua punch live.`);
    return;
  }

  // DEMO_IT03 live check-in (OPEN -> test check-out sớm trên UI)
  const it03Token = tokens.get('DEMO_IT03');
  const it03Status = (await apiRequest('GET', '/attendance/status', { token: it03Token })).result;
  if (it03Status.hasAssignmentToday && it03Status.nextAction === 'CHECK_IN') {
    await apiRequest('POST', '/attendance/check-in', {
      token: it03Token,
      body: {
        latitude: HQ_LAT,
        longitude: HQ_LON,
        gpsAccuracyMeters: 12,
        clientRequestId: `demo-live-in-${dates.todayIso}`,
      },
    });
    console.log(`  [punch:live] DEMO_IT03 check-in thành công qua API hôm nay (${dates.todayIso})`);
  } else {
    console.log(`  [punch:skip] DEMO_IT03 status hôm nay: nextAction=${it03Status.nextAction}`);
  }

  // Failed attempt 1: OUTSIDE_GEOFENCE (DEMO_IT04)
  const it04Token = tokens.get('DEMO_IT04');
  const it04Attempts = (await apiRequest('GET', '/attendance/attempts?limit=50', { token: it04Token })).result || [];
  const geoReqId = `demo-fail-geo-${dates.todayIso}`;
  if (!it04Attempts.some((a) => a.clientRequestId === geoReqId)) {
    const res = await apiRequest('POST', '/attendance/check-in', {
      token: it04Token,
      allowBusinessError: true,
      body: {
        latitude: 10.795,
        longitude: 106.725,
        gpsAccuracyMeters: 15,
        clientRequestId: geoReqId,
      },
    });
    console.log(`  [punch:fail-recorded] DEMO_IT04 ngoài geofence -> code=${res.code} (${res.message})`);
  } else {
    console.log('  [punch:skip] Attempt OUTSIDE_GEOFENCE của DEMO_IT04 hôm nay đã tồn tại.');
  }

  // Failed attempt 2: GPS_ACCURACY_EXCEEDED (DEMO_SALES03)
  const s03Token = tokens.get('DEMO_SALES03');
  const s03Attempts = (await apiRequest('GET', '/attendance/attempts?limit=50', { token: s03Token })).result || [];
  const accReqId = `demo-fail-acc-${dates.todayIso}`;
  if (!s03Attempts.some((a) => a.clientRequestId === accReqId)) {
    const res = await apiRequest('POST', '/attendance/check-in', {
      token: s03Token,
      allowBusinessError: true,
      body: {
        latitude: HQ_LAT,
        longitude: HQ_LON,
        gpsAccuracyMeters: 250,
        clientRequestId: accReqId,
      },
    });
    console.log(`  [punch:fail-recorded] DEMO_SALES03 sai số GPS lớn -> code=${res.code} (${res.message})`);
  } else {
    console.log('  [punch:skip] Attempt GPS_ACCURACY_EXCEEDED của DEMO_SALES03 hôm nay đã tồn tại.');
  }
}

async function main() {
  assertSafeEnvironment();

  if (isReset) {
    await handleReset();
    return;
  }

  const todayIso = getVnDateParts();
  const currentYear = Number(todayIso.slice(0, 4));
  const dates = buildWorkdayHelpers(todayIso);
  const demoEmployees = buildDemoEmployees(todayIso);

  console.log(`API_BASE=${API_BASE} | Ngày làm việc (VN)=${todayIso} | step=${stepArg}`);
  const adminToken = await login(ADMIN_EMAIL, ADMIN_PASSWORD);

  if (stepArg === 'setup' || stepArg === 'auto') {
    await runSetup(adminToken, demoEmployees, currentYear);
  }

  if (stepArg === 'workflows') {
    await runWorkflows(adminToken, demoEmployees, dates);
  } else if (stepArg === 'auto') {
    const mgrToken = await login('manager.it@demo.hrms.local', DEMO_PASSWORD);
    const mgrMe = (await apiRequest('GET', '/auth/me', { token: mgrToken })).result;
    if ((mgrMe.roles || []).includes('MANAGER')) {
      await runWorkflows(adminToken, demoEmployees, dates);
    } else {
      console.log('\n[BƯỚC TIẾP THEO] Hãy chạy history.sql trong Postgres rồi chạy: node hrms-web/dev-seed/seed.mjs --step=workflows');
    }
  }

  console.log('\nHoàn tất script seed.');
}

main().catch((err) => {
  console.error('\n[LỖI SEED]', err);
  process.exit(1);
});
