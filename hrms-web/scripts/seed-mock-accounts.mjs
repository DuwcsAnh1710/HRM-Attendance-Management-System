// Nạp tài khoản mẫu vào hrms-api THẬT qua REST API (không đụng SQL, không sửa code backend).
// Đặt file này ở: hrms-web/scripts/seed-mock-accounts.mjs   (Node >= 18)
// Chạy:  node scripts/seed-mock-accounts.mjs
// Biến môi trường (tùy chọn): API_BASE, ADMIN_EMAIL, ADMIN_PASSWORD
//
// LƯU Ý: API tạo nhân viên chỉ gán sẵn role EMPLOYEE. Backend chưa có API đổi role,
// nên HR / MANAGER phải gán bằng SQL, script sẽ in ra lệnh ở cuối.

const API = process.env.API_BASE || 'http://localhost:8081/api';
const ADMIN_EMAIL = process.env.ADMIN_EMAIL || 'admin@hrms.local';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Admin@12345';

// Khớp với dữ liệu mẫu trong hrms-web/src/mocks/mockData.js
const DEPARTMENTS = [
  { departmentCode: 'PB01', departmentName: 'Kỹ thuật', description: 'Phát triển sản phẩm phần mềm và hạ tầng kỹ thuật' },
  { departmentCode: 'PB02', departmentName: 'Nhân sự', description: 'Quản trị hồ sơ nhân sự, chấm công và chính sách nội bộ' },
  { departmentCode: 'PB03', departmentName: 'Kinh doanh', description: 'Phát triển thị trường và chăm sóc khách hàng doanh nghiệp' },
  { departmentCode: 'PB04', departmentName: 'Vận hành', description: 'Điều phối quy trình vận hành và hỗ trợ nội bộ' },
  { departmentCode: 'PB05', departmentName: 'Kế toán', description: 'Quản lý tài chính và chứng từ doanh nghiệp' },
];
const POSITIONS = [
  { positionCode: 'CV01', positionName: 'Trưởng phòng', description: 'Điều hành phòng ban' },
  { positionCode: 'CV02', positionName: 'Lập trình viên', description: 'Phát triển sản phẩm' },
  { positionCode: 'CV03', positionName: 'Kiểm thử viên', description: 'Kiểm thử phần mềm' },
  { positionCode: 'CV04', positionName: 'Chuyên viên HR', description: 'Nghiệp vụ nhân sự' },
  { positionCode: 'CV05', positionName: 'Chuyên viên', description: 'Nghiệp vụ chuyên môn theo phòng ban' },
];
const PASSWORD = 'Demo@12345'; // mật khẩu chung cho tài khoản demo, tối thiểu 8 ký tự
const ACCOUNTS = [
  { code: 'NV0008', name: 'Nguyễn Minh Anh', email: 'hr@hrm.vn', dept: 'PB02', pos: 'CV04', role: 'HR', hireDate: '2024-03-18', phone: '0901 222 008', gender: 'Nữ' },
  { code: 'NV0004', name: 'Trần Vĩ Ân', email: 'manager@hrm.vn', dept: 'PB01', pos: 'CV01', role: 'MANAGER', hireDate: '2024-01-06', phone: '0901 333 004', gender: 'Nam' },
  { code: 'NV0018', name: 'Lê Đức Anh', email: 'employee@hrm.vn', dept: 'PB01', pos: 'CV02', role: 'EMPLOYEE', hireDate: '2025-08-12', phone: '0901 234 567', gender: 'Nam' },
  { code: 'NV0041', name: 'Trần Thu Hà', email: 'ha.tran@hrm.vn', dept: 'PB01', pos: 'CV03', role: 'EMPLOYEE', hireDate: '2025-06-01', phone: '0908 444 041', gender: 'Nữ' },
  { code: 'NV0024', name: 'Nguyễn Hoàng Nam', email: 'nam.nguyen@hrm.vn', dept: 'PB01', pos: 'CV02', role: 'EMPLOYEE', hireDate: '2024-09-15', phone: '0909 555 024', gender: 'Nam' },
  { code: 'NV0052', name: 'Phạm Gia Huy', email: 'huy.pham@hrm.vn', dept: 'PB03', pos: 'CV05', role: 'EMPLOYEE', hireDate: '2025-02-10', phone: '0912 666 052', gender: 'Nam' },
];

let token = '';
async function call(method, path, body) {
  const res = await fetch(API + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => ({}));
  return { status: res.status, json };
}
const ok = (r) => r.json?.code === 1000;

const login = await call('POST', '/auth/log-in', { username: ADMIN_EMAIL, password: ADMIN_PASSWORD });
if (!ok(login) || !login.json.result?.token) {
  console.error('Đăng nhập admin thất bại. Kiểm tra hrms-api đang chạy và ADMIN_EMAIL/ADMIN_PASSWORD.', login.status, login.json);
  process.exit(1);
}
token = login.json.result.token;

const list = async (p) => (await call('GET', `${p}?size=200`)).json?.result;
const rows = (r) => (Array.isArray(r) ? r : r?.content ?? r?.items ?? []);

const deptId = {};
const posId = {};
const existingD = rows(await list('/departments'));
const existingP = rows(await list('/positions'));
for (const d of DEPARTMENTS) {
  let row = existingD.find((x) => x.departmentCode === d.departmentCode);
  if (!row) {
    const r = await call('POST', '/departments', d);
    row = r.json?.result;
    console.log('dept', d.departmentCode, ok(r) ? 'created' : r.json);
  }
  deptId[d.departmentCode] = row?.departmentId;
}
for (const p of POSITIONS) {
  let row = existingP.find((x) => x.positionCode === p.positionCode);
  if (!row) {
    const r = await call('POST', '/positions', p);
    row = r.json?.result;
    console.log('pos', p.positionCode, ok(r) ? 'created' : r.json);
  }
  posId[p.positionCode] = row?.positionId;
}

const today = new Date().toISOString().slice(0, 10);
for (const a of ACCOUNTS) {
  const r = await call('POST', '/employees', {
    employeeCode: a.code,
    fullName: a.name,
    email: a.email,
    password: PASSWORD,
    departmentId: deptId[a.dept],
    positionId: posId[a.pos],
    hireDate: a.hireDate || today,
    phone: a.phone,
    gender: a.gender,
  });
  console.log(a.email, ok(r) ? 'created' : `skip/lỗi: ${r.json?.message ?? r.status}`);
}

const needRole = ACCOUNTS.filter((a) => a.role !== 'EMPLOYEE');
console.log('\n=== Gán role bằng SQL (chạy 1 lần) ===');
console.log("docker exec -i hrms-postgres psql -U hrms_user -d hrms_db <<'SQL'");
for (const a of needRole) {
  console.log(`INSERT INTO employee_roles (employee_id, role_id, assigned_at)
SELECT e.employee_id, r.role_id, NOW() FROM employees e, roles r
WHERE lower(e.email)='${a.email}' AND r.role_code='${a.role}'
AND NOT EXISTS (SELECT 1 FROM employee_roles x WHERE x.employee_id=e.employee_id AND x.role_id=r.role_id);`);
}
console.log('SQL');
console.log(`\nĐăng nhập thử: ${ACCOUNTS.map((a) => a.email).join(', ')} / ${PASSWORD}`);
