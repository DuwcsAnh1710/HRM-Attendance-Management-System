import { USE_MOCK } from '../config/env';
import { apiClient } from './client';
import { mockService } from '../mocks/mockService';

export const authApi = {
  login: (payload) =>
    USE_MOCK ? mockService.login(payload) : apiClient.post('/auth/log-in', payload),
  logout: () =>
    USE_MOCK ? mockService.logout() : apiClient.post('/auth/log-out'),
  me: () =>
    USE_MOCK ? mockService.me() : apiClient.get('/auth/me'),
  changePassword: (payload) =>
    USE_MOCK ? mockService.changePassword(payload) : apiClient.post('/auth/change-password', payload),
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
};

export const accountApi = {
  list: (params) =>
    USE_MOCK ? mockService.getAccounts(params) : apiClient.get('/rbac/accounts', { params }),
  roles: () => apiClient.get('/rbac/roles'),
  updateRoles: (id, roles) => apiClient.put(`/rbac/employees/${id}/roles`, { roles }),
  listMock: (params) => mockService.getAccounts(params),
  updateRoleMock: (id, payload) => mockService.updateAccountRole(id, payload),
  updateStatusMock: (id, status) => mockService.updateAccountStatus(id, status),
};
