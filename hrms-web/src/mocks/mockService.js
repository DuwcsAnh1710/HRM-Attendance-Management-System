import { ApiError } from '../api/client';
import { toIsoDate } from '../utils/format';
import {
  INITIAL_ATTENDANCE_RECORDS,
  INITIAL_DEPARTMENTS,
  INITIAL_EMPLOYEES,
  INITIAL_LEAVE_REQUESTS,
  INITIAL_LEAVE_TYPES,
  INITIAL_POSITIONS,
  MOCK_ROLES_PERMISSIONS,
  MOCK_WEEKLY_SERIES,
} from './mockData';

const clone = (v) => JSON.parse(JSON.stringify(v));

let departments = clone(INITIAL_DEPARTMENTS);
let positions = clone(INITIAL_POSITIONS);
let employees = clone(INITIAL_EMPLOYEES);
let leaveTypes = clone(INITIAL_LEAVE_TYPES);
let leaveRequests = clone(INITIAL_LEAVE_REQUESTS);
let attendanceRecords = clone(INITIAL_ATTENDANCE_RECORDS);
let currentUserId = localStorage.getItem('hrms_mock_user_id') || 'emp-hr';

const delay = (ms = 160) => new Promise((r) => setTimeout(r, ms));

function currentEmployee() {
  return employees.find((e) => e.employeeId === currentUserId) || employees[0];
}

function toProfile(emp) {
  const roleCode = emp.roleCode || 'EMPLOYEE';
  return {
    employeeId: emp.employeeId,
    employeeCode: emp.employeeCode,
    fullName: emp.fullName,
    email: emp.email,
    phone: emp.phone,
    avatarUrl: null,
    status: emp.status,
    roles: [roleCode],
    permissions: MOCK_ROLES_PERMISSIONS[roleCode] || MOCK_ROLES_PERMISSIONS.EMPLOYEE,
    departmentId: emp.departmentId,
    positionId: emp.positionId,
    dateOfBirth: emp.dateOfBirth,
    gender: emp.gender,
    hireDate: emp.hireDate,
    managerName: emp.managerName,
    manageScope: emp.manageScope,
  };
}

function paginate(items, page = 0, size = 20) {
  const start = page * size;
  const content = items.slice(start, start + size);
  return {
    content,
    totalElements: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / size)),
    number: page,
    size,
  };
}

export const mockService = {
  async login({ username, password }) {
    await delay();
    const email = (username || '').trim().toLowerCase();
    if (email === 'disabled@hrm.vn') {
      throw new ApiError({
        status: 400,
        code: 1007,
        message: 'Tài khoản đã bị vô hiệu hóa. Liên hệ Admin để được hỗ trợ.',
      });
    }
    const found = employees.find((e) => e.email.toLowerCase() === email);
    if (!found || !password || password.length < 8) {
      throw new ApiError({
        status: 401,
        code: 1006,
        message: 'Tài khoản hoặc mật khẩu chưa đúng. Vui lòng thử lại.',
      });
    }
    if (found.accountStatus === 'INACTIVE' || found.status === 'TERMINATED') {
      throw new ApiError({
        status: 400,
        code: 1007,
        message: 'Tài khoản đã bị vô hiệu hóa. Liên hệ Admin để được hỗ trợ.',
      });
    }
    currentUserId = found.employeeId;
    localStorage.setItem('hrms_mock_user_id', currentUserId);
    return { token: `mock-jwt-${found.employeeId}`, authenticated: true };
  },

  async logout() {
    await delay(80);
    localStorage.removeItem('hrms_mock_user_id');
  },

  async me() {
    await delay(80);
    return toProfile(currentEmployee());
  },

  async changePassword() {
    await delay();
  },

  async getEmployeeDashboard() {
    await delay();
    const me = currentEmployee();
    const myLeaves = leaveRequests.filter((l) => l.employeeId === me.employeeId);
    const myAtt = attendanceRecords.filter((a) => a.employeeId === me.employeeId);
    const totalMinutes = myAtt.reduce((sum, a) => sum + (a.totalWorkMinutes || 0), 0);
    const lateCount = myAtt.filter((a) => (a.lateMinutes || 0) > 0).length;
    return {
      today: toIsoDate(),
      totalWorkDays: myAtt.length,
      lateCount,
      absentCount: 0,
      totalWorkMinutes: totalMinutes,
      pendingLeaveRequests: myLeaves.filter((l) => l.status === 'PENDING').length,
      leaveBalances: [
        { typeCode: 'ANNUAL', typeName: 'Nghỉ phép năm', allocatedDays: 12, remainingDays: 10 },
      ],
      todayShifts: [
        {
          shiftCode: 'CA_HC',
          shiftName: 'Ca hành chính',
          startTime: '08:00:00',
          endTime: '17:00:00',
          isOvernight: false,
        },
      ],
    };
  },

  async getHrDashboard({ from, to }) {
    await delay();
    const pendingLeaves = leaveRequests.filter((l) => l.status === 'PENDING').length;
    return {
      from,
      to,
      totalEmployees: employees.length,
      activeEmployees: employees.filter((e) => e.status === 'ACTIVE').length,
      presentToday: attendanceRecords.filter((a) => a.workDate === toIsoDate()).length,
      lateToday: attendanceRecords.filter((a) => a.workDate === toIsoDate() && a.lateMinutes > 0).length,
      pendingLeaveApprovals: pendingLeaves,
      pendingAdjustmentApprovals: 0,
      weeklySeries: MOCK_WEEKLY_SERIES,
      headcounts: departments.map((d) => ({
        departmentName: d.departmentName,
        activeEmployees: employees.filter((e) => e.departmentId === d.departmentId && e.status === 'ACTIVE').length,
      })),
      attendanceByStatus: [
        { status: 'OPEN', count: attendanceRecords.filter((a) => a.status === 'OPEN').length },
        { status: 'COMPLETED', count: attendanceRecords.filter((a) => a.status === 'COMPLETED').length },
      ],
    };
  },

  async getManagerDashboard({ from, to }) {
    await delay();
    const me = currentEmployee();
    const deptEmployees = employees.filter((e) => e.departmentId === me.departmentId);
    const deptIds = new Set(deptEmployees.map((e) => e.employeeId));
    const pendingLeaves = leaveRequests.filter(
      (l) => l.status === 'PENDING' && deptIds.has(l.employeeId),
    ).length;
    return {
      from,
      to,
      totalEmployees: deptEmployees.length,
      activeEmployees: deptEmployees.filter((e) => e.status === 'ACTIVE').length,
      presentToday: attendanceRecords.filter(
        (a) => deptIds.has(a.employeeId) && a.workDate === toIsoDate(),
      ).length,
      lateToday: attendanceRecords.filter(
        (a) => deptIds.has(a.employeeId) && a.workDate === toIsoDate() && a.lateMinutes > 0,
      ).length,
      pendingLeaveApprovals: pendingLeaves,
      pendingAdjustmentApprovals: 0,
      weeklySeries: MOCK_WEEKLY_SERIES.map((d) => ({ ...d, count: Math.max(12, Math.round(d.count / 7)) })),
      lateArrivalsTop: attendanceRecords
        .filter((a) => deptIds.has(a.employeeId) && a.lateMinutes > 0)
        .map((a) => {
          const emp = employees.find((e) => e.employeeId === a.employeeId);
          return { employeeCode: emp?.employeeCode, fullName: emp?.fullName, lateDays: 1 };
        }),
    };
  },

  async searchEmployees({ keyword = '', departmentId = '', status = '', page = 0, size = 20 }) {
    await delay();
    const kw = keyword.trim().toLowerCase();
    const filtered = employees.filter((e) => {
      if (departmentId && e.departmentId !== departmentId) return false;
      if (status && e.status !== status) return false;
      if (
        kw &&
        !e.fullName.toLowerCase().includes(kw) &&
        !e.email.toLowerCase().includes(kw) &&
        !e.employeeCode.toLowerCase().includes(kw)
      ) {
        return false;
      }
      return true;
    });
    return paginate(filtered, page, size);
  },

  async getEmployee(id) {
    await delay(80);
    const found = employees.find((e) => e.employeeId === id);
    if (!found) {
      throw new ApiError({ status: 404, code: 1008, message: 'Không tìm thấy hồ sơ nhân viên.' });
    }
    return clone(found);
  },

  async createEmployee(payload) {
    await delay();
    if (employees.some((e) => e.employeeCode.toLowerCase() === payload.employeeCode.toLowerCase())) {
      throw new ApiError({ status: 400, code: 1009, message: 'Mã nhân viên đã tồn tại trong hệ thống.' });
    }
    if (employees.some((e) => e.email.toLowerCase() === payload.email.toLowerCase())) {
      throw new ApiError({ status: 400, code: 1009, message: 'Email đã tồn tại trong hệ thống.' });
    }
    const created = {
      employeeId: `emp-${Date.now()}`,
      ...payload,
      status: payload.status || 'ACTIVE',
      roleCode: 'EMPLOYEE',
      accountStatus: 'ACTIVE',
      manageScope: 'Cá nhân',
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    employees = [created, ...employees];
    return clone(created);
  },

  async updateEmployee(id, payload) {
    await delay();
    const idx = employees.findIndex((e) => e.employeeId === id);
    if (idx === -1) {
      throw new ApiError({ status: 404, code: 1008, message: 'Không tìm thấy hồ sơ nhân viên.' });
    }
    employees[idx] = { ...employees[idx], ...payload, updatedAt: new Date().toISOString() };
    return clone(employees[idx]);
  },

  async updateEmployeeStatus(id, status) {
    await delay();
    const idx = employees.findIndex((e) => e.employeeId === id);
    if (idx === -1) {
      throw new ApiError({ status: 404, code: 1008, message: 'Không tìm thấy hồ sơ nhân viên.' });
    }
    employees[idx] = { ...employees[idx], status, updatedAt: new Date().toISOString() };
    return clone(employees[idx]);
  },

  async searchDepartments({ keyword = '', page = 0, size = 50 }) {
    await delay();
    const kw = keyword.trim().toLowerCase();
    const filtered = departments.filter(
      (d) =>
        !kw ||
        d.departmentName.toLowerCase().includes(kw) ||
        d.departmentCode.toLowerCase().includes(kw),
    );
    return paginate(filtered, page, size);
  },

  async createDepartment(payload) {
    await delay();
    if (departments.some((d) => d.departmentCode.toLowerCase() === payload.departmentCode.toLowerCase())) {
      throw new ApiError({ status: 400, code: 1012, message: 'Mã phòng ban hoặc tên phòng ban đã tồn tại.' });
    }
    const item = {
      departmentId: `dept-${Date.now()}`,
      ...payload,
      status: payload.status || 'ACTIVE',
    };
    departments = [item, ...departments];
    return clone(item);
  },

  async updateDepartment(id, payload) {
    await delay();
    const idx = departments.findIndex((d) => d.departmentId === id);
    if (idx === -1) {
      throw new ApiError({ status: 400, code: 1011, message: 'Không tìm thấy phòng ban.' });
    }
    departments[idx] = { ...departments[idx], ...payload };
    return clone(departments[idx]);
  },

  async deleteDepartment(id) {
    await delay();
    departments = departments.map((d) =>
      d.departmentId === id ? { ...d, status: 'INACTIVE' } : d,
    );
  },

  async searchPositions({ keyword = '', page = 0, size = 50 }) {
    await delay();
    const kw = keyword.trim().toLowerCase();
    const filtered = positions.filter(
      (p) =>
        !kw ||
        p.positionName.toLowerCase().includes(kw) ||
        p.positionCode.toLowerCase().includes(kw),
    );
    return paginate(filtered, page, size);
  },

  async createPosition(payload) {
    await delay();
    if (positions.some((p) => p.positionCode.toLowerCase() === payload.positionCode.toLowerCase())) {
      throw new ApiError({ status: 400, code: 1014, message: 'Mã chức vụ hoặc tên chức vụ đã tồn tại.' });
    }
    const item = {
      positionId: `pos-${Date.now()}`,
      ...payload,
      status: payload.status || 'ACTIVE',
    };
    positions = [item, ...positions];
    return clone(item);
  },

  async updatePosition(id, payload) {
    await delay();
    const idx = positions.findIndex((p) => p.positionId === id);
    if (idx === -1) {
      throw new ApiError({ status: 400, code: 1013, message: 'Không tìm thấy chức vụ.' });
    }
    positions[idx] = { ...positions[idx], ...payload };
    return clone(positions[idx]);
  },

  async deletePosition(id) {
    await delay();
    positions = positions.map((p) =>
      p.positionId === id ? { ...p, status: 'INACTIVE' } : p,
    );
  },

  async getAttendanceStatus() {
    await delay();
    const me = currentEmployee();
    const today = toIsoDate();
    const todayRec = attendanceRecords.find(
      (a) => a.employeeId === me.employeeId && a.workDate === today,
    );
    return {
      workDate: today,
      shiftId: 'shift-1',
      shiftCode: 'CA_HC',
      shiftName: 'Ca hành chính',
      shiftStart: '08:00:00',
      shiftEnd: '17:00:00',
      isOvernight: false,
      hasAssignmentToday: true,
      attendanceId: todayRec?.attendanceId || null,
      attendanceStatus: todayRec?.status || null,
      firstCheckIn: todayRec?.firstCheckIn || null,
      lastCheckOut: todayRec?.lastCheckOut || null,
      nextAction: !todayRec
        ? 'CHECK_IN'
        : todayRec.lastCheckOut
          ? 'NONE'
          : 'CHECK_OUT',
      locationName: 'Văn phòng chính',
      allowedRadiusMeters: 200,
    };
  },

  async checkIn() {
    await delay();
    const me = currentEmployee();
    const today = toIsoDate();
    const existing = attendanceRecords.find(
      (a) => a.employeeId === me.employeeId && a.workDate === today,
    );
    if (existing) {
      throw new ApiError({ status: 400, code: 1035, message: 'Bạn đã check-in cho ca làm việc này rồi.' });
    }
    const now = new Date();
    const h = Number(new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', hour12: false }).format(now));
    const m = Number(new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', minute: '2-digit' }).format(now));
    const lateMinutes = Math.max(0, (h * 60 + m) - 8 * 60);
    const rec = {
      attendanceId: `att-${Date.now()}`,
      employeeId: me.employeeId,
      workDate: today,
      firstCheckIn: now.toISOString(),
      lastCheckOut: null,
      totalWorkMinutes: 0,
      lateMinutes,
      earlyLeaveMinutes: 0,
      status: 'OPEN',
      note: lateMinutes > 0 ? `Đi muộn ${lateMinutes} phút` : 'Đúng giờ',
    };
    attendanceRecords = [rec, ...attendanceRecords];
    return {
      attendanceId: rec.attendanceId,
      workDate: today,
      resultStatus: 'SUCCESS',
      eventTime: rec.firstCheckIn,
      firstCheckIn: rec.firstCheckIn,
      lateMinutes,
    };
  },

  async checkOut() {
    await delay();
    const me = currentEmployee();
    const today = toIsoDate();
    const idx = attendanceRecords.findIndex(
      (a) => a.employeeId === me.employeeId && a.workDate === today,
    );
    if (idx === -1) {
      throw new ApiError({ status: 400, code: 1037, message: 'Bạn cần check-in trước khi check-out.' });
    }
    if (attendanceRecords[idx].lastCheckOut) {
      throw new ApiError({ status: 400, code: 1036, message: 'Bạn đã check-out cho ca làm việc này rồi.' });
    }
    const now = new Date();
    const startMs = new Date(attendanceRecords[idx].firstCheckIn).getTime();
    const totalMinutes = Math.max(1, Math.round((now.getTime() - startMs) / 60000));
    const h = Number(new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', hour12: false }).format(now));
    const m = Number(new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', minute: '2-digit' }).format(now));
    const earlyLeaveMinutes = Math.max(0, 17 * 60 - (h * 60 + m));
    attendanceRecords[idx] = {
      ...attendanceRecords[idx],
      lastCheckOut: now.toISOString(),
      totalWorkMinutes: totalMinutes,
      earlyLeaveMinutes,
      status: 'COMPLETED',
    };
    return {
      attendanceId: attendanceRecords[idx].attendanceId,
      workDate: today,
      resultStatus: 'SUCCESS',
      eventTime: now.toISOString(),
      lastCheckOut: now.toISOString(),
      earlyLeaveMinutes,
    };
  },

  async getMyAttendanceHistory({ from, to }) {
    await delay();
    const me = currentEmployee();
    return clone(
      attendanceRecords.filter((a) => {
        if (a.employeeId !== me.employeeId) return false;
        if (from && a.workDate < from) return false;
        if (to && a.workDate > to) return false;
        return true;
      }),
    );
  },

  async getOrgAttendance({ keyword = '', departmentId = '', filter = '' }) {
    await delay();
    const kw = keyword.trim().toLowerCase();
    return clone(
      attendanceRecords
        .map((a) => {
          const emp = employees.find((e) => e.employeeId === a.employeeId);
          return {
            ...a,
            employeeName: emp?.fullName || 'Nhân viên',
            employeeCode: emp?.employeeCode || '—',
            departmentId: emp?.departmentId || '',
          };
        })
        .filter((item) => {
          if (departmentId && item.departmentId !== departmentId) return false;
          if (kw && !item.employeeName.toLowerCase().includes(kw) && !item.employeeCode.toLowerCase().includes(kw)) {
            return false;
          }
          if (filter === 'LATE' && item.lateMinutes <= 0) return false;
          if (filter === 'EARLY' && item.earlyLeaveMinutes <= 0) return false;
          if (filter === 'MISSING_OUT' && item.lastCheckOut) return false;
          return true;
        }),
    );
  },

  async getLeaveTypes() {
    await delay(80);
    return clone(leaveTypes);
  },

  async getMyLeaveRequests() {
    await delay();
    const me = currentEmployee();
    return clone(leaveRequests.filter((l) => l.employeeId === me.employeeId));
  },

  async createLeaveRequest(payload) {
    await delay();
    const me = currentEmployee();
    if (payload.endDate < payload.startDate) {
      throw new ApiError({ status: 400, code: 1027, message: 'Ngày kết thúc không được trước ngày bắt đầu.' });
    }
    const lt = leaveTypes.find((t) => t.leaveTypeId === payload.leaveTypeId);
    const startMs = new Date(payload.startDate).getTime();
    const endMs = new Date(payload.endDate).getTime();
    const days = Math.max(1, Math.round((endMs - startMs) / 86400000) + 1);
    const item = {
      requestId: `NP${Math.floor(1000 + Math.random() * 9000)}`,
      employeeId: me.employeeId,
      leaveTypeId: payload.leaveTypeId,
      typeCode: lt?.typeCode || 'ANNUAL',
      typeName: lt?.typeName || 'Nghỉ phép',
      startDate: payload.startDate,
      endDate: payload.endDate,
      startPeriod: payload.startPeriod || 'FULL_DAY',
      endPeriod: payload.endPeriod || 'FULL_DAY',
      totalDays: days,
      reason: payload.reason,
      note: payload.note || '',
      status: 'PENDING',
      approverName: null,
      comments: null,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    leaveRequests = [item, ...leaveRequests];
    return clone(item);
  },

  async cancelLeaveRequest(id) {
    await delay();
    const idx = leaveRequests.findIndex((l) => l.requestId === id);
    if (idx === -1) {
      throw new ApiError({ status: 400, code: 1056, message: 'Không tìm thấy đơn nghỉ phép.' });
    }
    leaveRequests[idx] = { ...leaveRequests[idx], status: 'CANCELLED', updatedAt: new Date().toISOString() };
    return clone(leaveRequests[idx]);
  },

  async getPendingLeaveRequests({ page = 0, size = 20 }) {
    await delay();
    const me = currentEmployee();
    const role = me.roleCode;
    const deptIds = new Set(
      employees.filter((e) => e.departmentId === me.departmentId).map((e) => e.employeeId),
    );
    const items = leaveRequests.filter((l) => {
      if (l.status !== 'PENDING') return false;
      if (role === 'MANAGER') return deptIds.has(l.employeeId);
      return true;
    });
    return paginate(items, page, size);
  },

  async decideLeaveRequest(id, { decision, comments }) {
    await delay();
    const me = currentEmployee();
    const idx = leaveRequests.findIndex((l) => l.requestId === id);
    if (idx === -1) {
      throw new ApiError({ status: 400, code: 1056, message: 'Không tìm thấy đơn nghỉ phép.' });
    }
    if (leaveRequests[idx].employeeId === me.employeeId) {
      throw new ApiError({ status: 403, code: 1010, message: 'Bạn không thể tự duyệt đơn nghỉ của chính mình.' });
    }
    leaveRequests[idx] = {
      ...leaveRequests[idx],
      status: decision,
      approverName: me.fullName,
      comments: comments || null,
      updatedAt: new Date().toISOString(),
    };
    return clone(leaveRequests[idx]);
  },

  async getAccounts({ keyword = '', roleCode = '', accountStatus = '' }) {
    await delay();
    const kw = keyword.trim().toLowerCase();
    return clone(
      employees.filter((e) => {
        if (roleCode && e.roleCode !== roleCode) return false;
        if (accountStatus && e.accountStatus !== accountStatus) return false;
        if (
          kw &&
          !e.email.toLowerCase().includes(kw) &&
          !e.fullName.toLowerCase().includes(kw) &&
          !e.employeeCode.toLowerCase().includes(kw)
        ) {
          return false;
        }
        return true;
      }),
    );
  },

  async updateAccountRole(id, { roleCode, manageScope }) {
    await delay();
    const idx = employees.findIndex((e) => e.employeeId === id);
    if (idx !== -1) {
      employees[idx] = { ...employees[idx], roleCode, manageScope };
    }
    return clone(employees[idx]);
  },

  async updateAccountStatus(id, accountStatus) {
    await delay();
    const idx = employees.findIndex((e) => e.employeeId === id);
    if (idx !== -1) {
      employees[idx] = { ...employees[idx], accountStatus };
    }
    return clone(employees[idx]);
  },
};
