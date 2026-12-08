import { USE_MOCK } from '../config/env';
import { apiClient, downloadCsv, revokeStoredSession } from './client';
import { mockService } from '../mocks/mockService';

export const authApi = {
  login: (payload) =>
    USE_MOCK ? mockService.login(payload) : apiClient.post('/auth/log-in', payload),
  logout: (sessionId) =>
    USE_MOCK ? mockService.logout() : revokeStoredSession(sessionId),
  me: () =>
    USE_MOCK ? mockService.me() : apiClient.get('/auth/me'),
  changePassword: (payload) =>
    USE_MOCK ? mockService.changePassword(payload) : apiClient.post('/auth/change-password', payload),
  forgotPassword: (email) => apiClient.post('/auth/forgot-password', { email }),
  resetPassword: (token, newPassword) => apiClient.post('/auth/reset-password', { token, newPassword }),
};

export const notificationApi = {
  getMyNotifications: ({ unreadOnly = false, page = 0, size = 20 } = {}, { signal } = {}) =>
    apiClient.get('/me/notifications', { params: { unreadOnly, page, size }, signal }),
  markNotificationRead: (id, { signal } = {}) =>
    apiClient.patch(`/me/notifications/${id}/read`, undefined, { signal }),
  markAllNotificationsRead: ({ signal } = {}) =>
    apiClient.patch('/me/notifications/read-all', undefined, { signal }),
};

export const dashboardApi = {
  me: (params) =>
    USE_MOCK ? mockService.getEmployeeDashboard(params) : apiClient.get('/dashboards/me', { params }),
  hr: (params) =>
    USE_MOCK ? mockService.getHrDashboard(params) : apiClient.get('/dashboards/hr', { params }),
  manager: (params) =>
    USE_MOCK ? mockService.getManagerDashboard(params) : apiClient.get('/dashboards/manager', { params }),
};

export const employeeApi = {
  search: (params) =>
    USE_MOCK ? mockService.searchEmployees(params) : apiClient.get('/employees', { params }),
  get: (id) =>
    USE_MOCK ? mockService.getEmployee(id) : apiClient.get(`/employees/${id}`),
  create: (payload) =>
    USE_MOCK ? mockService.createEmployee(payload) : apiClient.post('/employees', payload),
  update: (id, payload) =>
    USE_MOCK ? mockService.updateEmployee(id, payload) : apiClient.put(`/employees/${id}`, payload),
  updateStatus: (id, status) =>
    USE_MOCK
      ? mockService.updateEmployeeStatus(id, status)
      : apiClient.patch(`/employees/${id}/status`, null, { params: { status } }),
};

export const departmentApi = {
  search: (params) =>
    USE_MOCK ? mockService.searchDepartments(params) : apiClient.get('/departments', { params }),
  get: (id) => apiClient.get(`/departments/${id}`),
  create: (payload) =>
    USE_MOCK ? mockService.createDepartment(payload) : apiClient.post('/departments', payload),
  update: (id, payload) =>
    USE_MOCK ? mockService.updateDepartment(id, payload) : apiClient.put(`/departments/${id}`, payload),
  delete: (id) =>
    USE_MOCK ? mockService.deleteDepartment(id) : apiClient.delete(`/departments/${id}`),
};

export const positionApi = {
  search: (params) =>
    USE_MOCK ? mockService.searchPositions(params) : apiClient.get('/positions', { params }),
  get: (id) => apiClient.get(`/positions/${id}`),
  create: (payload) =>
    USE_MOCK ? mockService.createPosition(payload) : apiClient.post('/positions', payload),
  update: (id, payload) =>
    USE_MOCK ? mockService.updatePosition(id, payload) : apiClient.put(`/positions/${id}`, payload),
  delete: (id) =>
    USE_MOCK ? mockService.deletePosition(id) : apiClient.delete(`/positions/${id}`),
};

export const attendanceApi = {
  status: () =>
    USE_MOCK ? mockService.getAttendanceStatus() : apiClient.get('/attendance/status'),
  checkIn: (payload) =>
    USE_MOCK ? mockService.checkIn(payload) : apiClient.post('/attendance/check-in', payload),
  checkOut: (payload) =>
    USE_MOCK ? mockService.checkOut(payload) : apiClient.post('/attendance/check-out', payload),
  myHistory: (params) =>
    USE_MOCK ? mockService.getMyAttendanceHistory(params) : apiClient.get('/attendance/history', { params }),
  mySchedule: (params) => apiClient.get('/me/schedule', { params }),
  myAdjustments: () => apiClient.get('/attendance-adjustments/my'),
  requestAdjustment: (payload) => apiClient.post('/attendance-adjustments', payload),
  pendingAdjustments: (params) => apiClient.get('/attendance-adjustments/pending', { params }),
  decideAdjustment: (id, payload) => apiClient.post(`/attendance-adjustments/${id}/decision`, payload),
  manage: (params) =>
    USE_MOCK ? mockService.getOrgAttendance(params) : apiClient.get('/attendance/manage', { params }),
  orgAttendanceMock: (params) => mockService.getOrgAttendance(params),
};

export const leaveApi = {
  types: () => (USE_MOCK ? mockService.getLeaveTypes() : apiClient.get('/leave-types')),
  myRequests: () =>
    USE_MOCK ? mockService.getMyLeaveRequests() : apiClient.get('/leave-requests/my'),
  submit: (payload) =>
    USE_MOCK ? mockService.createLeaveRequest(payload) : apiClient.post('/leave-requests', payload),
  cancel: (id) =>
    USE_MOCK ? mockService.cancelLeaveRequest(id) : apiClient.post(`/leave-requests/${id}/cancel`),
  pending: (params) =>
    USE_MOCK ? mockService.getPendingLeaveRequests(params) : apiClient.get('/leave-requests/pending', { params }),
  manage: (params) =>
    USE_MOCK ? mockService.getPendingLeaveRequests(params) : apiClient.get('/leave-requests/manage', { params }),
  decide: (id, payload) =>
    USE_MOCK ? mockService.decideLeaveRequest(id, payload) : apiClient.post(`/leave-requests/${id}/decision`, payload),
  myBalances: (params) => apiClient.get('/leave-balances', { params }),
  allocate: ({ employeeId, leaveTypeId, year, days }) =>
    USE_MOCK
      ? mockService.allocateLeaveBalance({ employeeId, leaveTypeId, year, days })
      : apiClient.post('/leave-balances/allocate', null, {
          params: { employeeId, leaveTypeId, year, days },
        }),
};

export const accountApi = {
  list: (params) =>
    USE_MOCK ? mockService.getAccounts(params) : apiClient.get('/rbac/accounts', { params }),
  roles: () => (USE_MOCK ? mockService.getRoles() : apiClient.get('/rbac/roles')),
  updateRoles: (id, roles) => apiClient.put(`/rbac/employees/${id}/roles`, { roles }),
  updateRolePermissions: (roleId, permissionCodes) =>
    USE_MOCK
      ? mockService.updateRolePermissions(roleId, permissionCodes)
      : apiClient.put(`/roles/${roleId}/permissions`, { permissionCodes }),
  listMock: (params) => mockService.getAccounts(params),
  updateRoleMock: (id, payload) => mockService.updateAccountRole(id, payload),
  updateStatusMock: (id, status) => mockService.updateAccountStatus(id, status),
};

export const reportApi = {
  exportAttendance: ({ month, departmentId }) =>
    USE_MOCK
      ? mockService.exportCsvMock(
          `attendance-${month}.csv`,
          ['employee_code', 'full_name', 'work_date', 'status'],
          [['NV0012', 'Lê Hoàng Nam', `${month}-07`, 'OPEN']],
        )
      : downloadCsv('/attendance/export', { month, departmentId }, `attendance-${month}.csv`),
  exportLeaves: ({ year, departmentId }) =>
    USE_MOCK
      ? mockService.exportCsvMock(
          `leaves-${year}.csv`,
          ['employee_code', 'full_name', 'type_code', 'total_days', 'status'],
          [['NV0012', 'Lê Hoàng Nam', 'ANNUAL', '2.00', 'APPROVED']],
        )
      : downloadCsv('/leaves/export', { year, departmentId }, `leaves-${year}.csv`),
};

export const shiftApi = {
  search: (params) => (USE_MOCK ? mockService.searchShifts(params) : apiClient.get('/shifts', { params })),
  get: (id) => apiClient.get(`/shifts/${id}`),
  create: (payload) => (USE_MOCK ? mockService.createShift(payload) : apiClient.post('/shifts', payload)),
  update: (id, payload) =>
    USE_MOCK ? mockService.updateShift(id, payload) : apiClient.put(`/shifts/${id}`, payload),
  delete: (id) => (USE_MOCK ? mockService.deleteShift(id) : apiClient.delete(`/shifts/${id}`)),
  assignments: (employeeId) =>
    USE_MOCK
      ? mockService.getShiftAssignments(employeeId)
      : apiClient.get('/shift-assignments', { params: { employeeId } }),
  assign: (payload) =>
    USE_MOCK ? mockService.assignShift(payload) : apiClient.post('/shift-assignments', payload),
  unassign: (id) =>
    USE_MOCK ? mockService.unassignShift(id) : apiClient.delete(`/shift-assignments/${id}`),
};

export const workLocationApi = {
  list: (params) =>
    USE_MOCK ? mockService.listWorkLocations(params) : apiClient.get('/work-locations', { params }),
  get: (id) => apiClient.get(`/work-locations/${id}`),
  create: (payload) =>
    USE_MOCK ? mockService.createWorkLocation(payload) : apiClient.post('/work-locations', payload),
  update: (id, payload) =>
    USE_MOCK ? mockService.updateWorkLocation(id, payload) : apiClient.put(`/work-locations/${id}`, payload),
  delete: (id) =>
    USE_MOCK ? mockService.deleteWorkLocation(id) : apiClient.delete(`/work-locations/${id}`),
};

export const policyApi = {
  list: (params) =>
    USE_MOCK ? mockService.listPolicies(params) : apiClient.get('/attendance-policies', { params }),
  get: (id) => apiClient.get(`/attendance-policies/${id}`),
  create: (payload) =>
    USE_MOCK ? mockService.createPolicy(payload) : apiClient.post('/attendance-policies', payload),
  update: (id, payload) =>
    USE_MOCK ? mockService.updatePolicy(id, payload) : apiClient.put(`/attendance-policies/${id}`, payload),
  delete: (id) =>
    USE_MOCK ? mockService.deletePolicy(id) : apiClient.delete(`/attendance-policies/${id}`),
};

export const deviceApi = {
  list: (params) => (USE_MOCK ? mockService.listDevices(params) : apiClient.get('/devices', { params })),
  get: (id) => apiClient.get(`/devices/${id}`),
  updateStatus: (id, status) =>
    USE_MOCK
      ? mockService.updateDeviceStatus(id, status)
      : apiClient.patch(`/devices/${id}/status`, { status }),
  revoke: (id) => (USE_MOCK ? mockService.revokeDevice(id) : apiClient.delete(`/devices/${id}`)),
};

export const biometricAdminApi = {
  list: (params) =>
    USE_MOCK
      ? mockService.listBiometricEmployees(params)
      : apiClient.get('/admin/biometric/employees', { params }),
  get: (employeeId) =>
    USE_MOCK
      ? mockService.getBiometricDetail(employeeId)
      : apiClient.get(`/admin/biometric/employees/${employeeId}`),
  revoke: (employeeId, reason) =>
    USE_MOCK
      ? mockService.revokeBiometric(employeeId, reason)
      : apiClient.post(`/admin/biometric/employees/${employeeId}/revoke`, null, {
          params: reason ? { reason } : undefined,
        }),
  purge: (employeeId) =>
    USE_MOCK
      ? mockService.purgeBiometric(employeeId)
      : apiClient.delete(`/admin/biometric/employees/${employeeId}/purge`),
};
