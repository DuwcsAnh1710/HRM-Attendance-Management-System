import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import logoHrm from '../../assets/logo-hrm.png';
import { useAuth } from '../../auth/useAuth';
import { USE_MOCK } from '../../config/env';
import { formatDateDot } from '../../utils/format';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { Icon } from '../ui/Icon';
import { NotificationBell } from './NotificationBell';
import './AppLayout.css';

const ROUTE_TITLES = [
  ['/dashboard', 'Tổng quan'],
  ['/employees/new', 'Thêm nhân viên'],
  ['/employees', 'Nhân viên'],
  ['/departments', 'Tổ chức'],
  ['/positions', 'Chức vụ'],
  ['/attendance', 'Quản lý chấm công'],
  ['/shifts', 'Ca làm việc'],
  ['/shift-assignments', 'Gán ca làm việc'],
  ['/approval', 'Xử lý nghỉ phép'],
  ['/leave-balances', 'Cấp số dư phép năm'],
  ['/personal', 'Tổng quan của tôi'],
  ['/clock', 'Chấm công của tôi'],
  ['/myleave', 'Nghỉ phép của tôi'],
  ['/profile', 'Hồ sơ cá nhân'],
  ['/accounts', 'Tài khoản'],
  ['/permissions', 'Phân quyền'],
  ['/work-locations', 'Địa điểm làm việc'],
  ['/attendance-policies', 'Chính sách chấm công'],
  ['/devices', 'Thiết bị chấm công'],
  ['/biometrics', 'Sinh trắc học'],
];

const ROLE_LABELS = {
  ADMIN: 'Admin · HRM nội bộ',
  HR: 'HR · HRM nội bộ',
  MANAGER: 'Manager · Phạm vi nhóm',
  EMPLOYEE: 'Employee · HRM nội bộ',
};

const SCOPE_LABELS = {
  ADMIN: 'Toàn doanh nghiệp',
  HR: 'Toàn doanh nghiệp',
  MANAGER: 'Phạm vi phòng ban',
  EMPLOYEE: 'Cá nhân',
};

export function AppLayout() {
  const { user, primaryRole, hasPermission, hasRole, logout } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (!drawerOpen) return undefined;
    const onKey = (e) => {
      if (e.key === 'Escape') setDrawerOpen(false);
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [drawerOpen]);

  const currentTitle =
    ROUTE_TITLES.find(([prefix]) => location.pathname.startsWith(prefix))?.[1] || 'Không gian làm việc';

  const managementItems = [
    {
      to: '/dashboard',
      label: 'Tổng quan',
      icon: 'overview',
      visible: hasPermission('REPORT_VIEW') || ['ADMIN', 'HR', 'MANAGER'].includes(primaryRole),
    },
    {
      to: '/employees',
      label: 'Nhân viên',
      icon: 'users',
      visible: hasPermission('EMPLOYEE_READ'),
    },
    {
      to: '/departments',
      label: 'Tổ chức',
      icon: 'organization',
      visible: hasPermission('DEPARTMENT_READ') || hasPermission('POSITION_READ'),
    },
    {
      to: '/attendance',
      label: 'Quản lý chấm công',
      icon: 'clock',
      visible: hasPermission('REPORT_VIEW') || hasPermission('ATTENDANCE_ADJUST_APPROVE'),
    },
    {
      to: '/shifts',
      label: 'Ca làm việc',
      icon: 'clock',
      visible: hasPermission('SHIFT_READ') || hasPermission('SHIFT_WRITE'),
    },
    {
      to: '/approval',
      label: 'Xử lý nghỉ phép',
      icon: 'calendar',
      visible: hasPermission('LEAVE_APPROVE'),
    },
    {
      to: '/leave-balances',
      label: 'Cấp số dư phép',
      icon: 'calendar',
      visible: hasPermission('LEAVE_BALANCE_MANAGE'),
    },
  ].filter((item) => item.visible);

  const personalItems = [
    { to: '/personal', label: 'Tổng quan của tôi', icon: 'overview' },
    { to: '/clock', label: 'Chấm công của tôi', icon: 'clock' },
    { to: '/myleave', label: 'Nghỉ phép của tôi', icon: 'calendar' },
    { to: '/profile', label: 'Hồ sơ cá nhân', icon: 'person' },
  ];

  const adminItems = [
    {
      to: '/accounts',
      label: 'Tài khoản',
      icon: 'shield',
      visible: hasRole('ADMIN') || hasPermission('RBAC_MANAGE'),
    },
    {
      to: '/permissions',
      label: 'Phân quyền',
      icon: 'shield',
      visible: hasRole('ADMIN') || hasPermission('RBAC_MANAGE'),
    },
    {
      to: '/work-locations',
      label: 'Địa điểm làm việc',
      icon: 'mapPin',
      visible: hasPermission('LOCATION_READ') || hasPermission('LOCATION_WRITE'),
    },
    {
      to: '/attendance-policies',
      label: 'Chính sách chấm công',
      icon: 'sliders',
      visible: hasPermission('POLICY_READ') || hasPermission('POLICY_WRITE'),
    },
    {
      to: '/devices',
      label: 'Thiết bị chấm công',
      icon: 'device',
      visible: hasPermission('DEVICE_READ') || hasPermission('DEVICE_WRITE'),
    },
    {
      to: '/biometrics',
      label: 'Sinh trắc học',
      icon: 'biometric',
      visible: (hasRole('ADMIN') || hasRole('HR')) && (hasPermission('BIOMETRIC_READ') || hasPermission('BIOMETRIC_WRITE')),
    },
  ].filter((item) => item.visible);

  const handleLogout = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="app-shell">
      <div
        className={`drawer-backdrop ${drawerOpen ? 'drawer-backdrop--open' : ''}`}
        onClick={() => setDrawerOpen(false)}
        aria-hidden="true"
      />
      <aside className={`sidebar ${drawerOpen ? 'sidebar--open' : ''}`} aria-label="Điều hướng chính">
        <div className="sidebar-top-row">
          <div className="sidebar-brand-box">
            <img src={logoHrm} alt="Logo HRM" className="sidebar-logo" />
          </div>
          <button
            type="button"
            className="sidebar-close-btn"
            onClick={() => setDrawerOpen(false)}
            aria-label="Đóng menu"
          >
            <Icon name="close" />
          </button>
        </div>
        <p className="sidebar-tagline">NHÂN SỰ &amp; CHẤM CÔNG</p>
        <hr className="sidebar-divider" />

        {managementItems.length > 0 && (
          <>
            <p className="sidebar-group-label">QUẢN LÝ</p>
            <nav className="sidebar-nav" aria-label="Nhóm quản lý">
              {managementItems.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => `nav-item ${isActive ? 'nav-item--active' : ''}`}
                >
                  <Icon name={item.icon} className="nav-item-icon" />
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </nav>
          </>
        )}

        <p className="sidebar-group-label">CÁ NHÂN</p>
        <nav className="sidebar-nav" aria-label="Nhóm cá nhân">
          {personalItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => `nav-item ${isActive ? 'nav-item--active' : ''}`}
            >
              <Icon name={item.icon} className="nav-item-icon" />
              <span>{item.label}</span>
            </NavLink>
          ))}
        </nav>

        {adminItems.length > 0 && (
          <>
            <p className="sidebar-group-label">QUẢN TRỊ</p>
            <nav className="sidebar-nav" aria-label="Nhóm quản trị">
              {adminItems.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => `nav-item ${isActive ? 'nav-item--active' : ''}`}
                >
                  <Icon name={item.icon} className="nav-item-icon" />
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </nav>
          </>
        )}

        <div className="sidebar-spacer" />
        <hr className="sidebar-divider" />
        <div className="sidebar-user">
          <span className="sidebar-user-name">{user?.fullName || 'Người dùng'}</span>
          <span className="sidebar-user-role">{ROLE_LABELS[primaryRole]}</span>
        </div>
        <Button
          variant="text"
          fullWidth
          loading={loggingOut}
          onClick={handleLogout}
        >
          Đăng xuất
        </Button>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="topbar-menu-btn"
              onClick={() => setDrawerOpen(true)}
              aria-label="Mở menu điều hướng"
              aria-expanded={drawerOpen}
            >
              <Icon name="menu" />
            </button>
            <p className="topbar-breadcrumb">
              Không gian làm việc &nbsp;/&nbsp; {currentTitle}
            </p>
          </div>
          <div className="topbar-right">
            {USE_MOCK && <Badge variant="warning">Dữ liệu mẫu (Mock)</Badge>}
            <Badge variant="neutral">{SCOPE_LABELS[primaryRole]}</Badge>
            <span className="topbar-date">{formatDateDot(new Date())}</span>
            {!USE_MOCK && !loggingOut && <NotificationBell key={user?.employeeId} />}
          </div>
        </header>

        <main className="page-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
