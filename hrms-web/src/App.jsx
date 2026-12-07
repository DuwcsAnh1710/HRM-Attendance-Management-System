import { useCallback } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { useAuth } from './auth/useAuth';
import { RequireAuth, RequirePermission } from './auth/RouteGuard';
import { AppLayout } from './components/layout/AppLayout';
import { AccountsPage } from './pages/AccountsPage';
import { AttendanceManagePage } from './pages/AttendanceManagePage';
import { DashboardPage } from './pages/DashboardPage';
import { DepartmentsPage } from './pages/DepartmentsPage';
import { EmployeeDetailPage } from './pages/EmployeeDetailPage';
import { EmployeeFormPage } from './pages/EmployeeFormPage';
import { EmployeesPage } from './pages/EmployeesPage';
import { LeaveApprovalPage } from './pages/LeaveApprovalPage';
import { LoginPage } from './pages/LoginPage';
import { MyAttendancePage } from './pages/MyAttendancePage';
import { MyLeavePage } from './pages/MyLeavePage';
import { PermissionsPage } from './pages/PermissionsPage';
import { PersonalDashboardPage } from './pages/PersonalDashboardPage';
import { PositionsPage } from './pages/PositionsPage';
import { ProfilePage } from './pages/ProfilePage';
import { ExpiredPage, ForbiddenPage, NotFoundPage } from './pages/SystemPages';

function HomeRedirect() {
  const { isAuthenticated, loading, defaultHomeRoute } = useAuth();
  if (loading) return null;
  if (!isAuthenticated) return <Navigate to="/login" replace />;
  return <Navigate to={defaultHomeRoute()} replace />;
}

function AppRoutes() {
  const navigate = useNavigate();
  const handleExpired = useCallback(() => {
    navigate('/expired', { replace: true });
  }, [navigate]);

  return (
    <AuthProvider onSessionExpired={handleExpired}>
      <Routes>
        <Route path="/" element={<HomeRedirect />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/403" element={<ForbiddenPage />} />
        <Route path="/expired" element={<ExpiredPage />} />

        <Route
          element={
            <RequireAuth>
              <AppLayout />
            </RequireAuth>
          }
        >
          <Route
            path="/dashboard"
            element={
              <RequirePermission permissions={['REPORT_VIEW']}>
                <DashboardPage />
              </RequirePermission>
            }
          />
          <Route path="/personal" element={<PersonalDashboardPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route
            path="/employees"
            element={
              <RequirePermission permissions={['EMPLOYEE_READ']}>
                <EmployeesPage />
              </RequirePermission>
            }
          />
          <Route
            path="/employees/new"
            element={
              <RequirePermission permissions={['EMPLOYEE_WRITE']}>
                <EmployeeFormPage />
              </RequirePermission>
            }
          />
          <Route
            path="/employees/:id"
            element={
              <RequirePermission permissions={['EMPLOYEE_READ']}>
                <EmployeeDetailPage />
              </RequirePermission>
            }
          />
          <Route
            path="/employees/:id/edit"
            element={
              <RequirePermission permissions={['EMPLOYEE_WRITE']}>
                <EmployeeFormPage />
              </RequirePermission>
            }
          />
          <Route
            path="/departments"
            element={
              <RequirePermission permissions={['DEPARTMENT_READ']}>
                <DepartmentsPage />
              </RequirePermission>
            }
          />
          <Route
            path="/positions"
            element={
              <RequirePermission permissions={['POSITION_READ']}>
                <PositionsPage />
              </RequirePermission>
            }
          />
          <Route path="/clock" element={<MyAttendancePage />} />
          <Route
            path="/attendance"
            element={
              <RequirePermission permissions={['REPORT_VIEW', 'ATTENDANCE_ADJUST_APPROVE']}>
                <AttendanceManagePage />
              </RequirePermission>
            }
          />
          <Route
            path="/myleave"
            element={
              <RequirePermission permissions={['LEAVE_READ']}>
                <MyLeavePage />
              </RequirePermission>
            }
          />
          <Route
            path="/approval"
            element={
              <RequirePermission permissions={['LEAVE_APPROVE']}>
                <LeaveApprovalPage />
              </RequirePermission>
            }
          />
          <Route
            path="/accounts"
            element={
              <RequirePermission roles={['ADMIN']}>
                <AccountsPage />
              </RequirePermission>
            }
          />
          <Route
            path="/permissions"
            element={
              <RequirePermission roles={['ADMIN']}>
                <PermissionsPage />
              </RequirePermission>
            }
          />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </AuthProvider>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
