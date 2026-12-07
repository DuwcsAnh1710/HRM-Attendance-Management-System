import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import logoHrm from '../assets/logo-hrm.png';
import { useAuth } from '../auth/useAuth';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Banner } from '../components/ui/StateBlocks';
import { USE_MOCK } from '../config/env';
import './LoginPage.css';

const MOCK_ACCOUNTS = [
  { label: 'Admin (admin@hrm.vn)', email: 'admin@hrm.vn' },
  { label: 'HR (hr@hrm.vn)', email: 'hr@hrm.vn' },
  { label: 'Manager (manager@hrm.vn)', email: 'manager@hrm.vn' },
  { label: 'Employee (employee@hrm.vn)', email: 'employee@hrm.vn' },
  { label: 'Vô hiệu hóa (disabled@hrm.vn)', email: 'disabled@hrm.vn' },
];

export function LoginPage() {
  const { isAuthenticated, defaultHomeRoute, login } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  if (isAuthenticated) {
    return <Navigate to={defaultHomeRoute()} replace />;
  }

  const validate = () => {
    const errs = {};
    if (!username.trim()) {
      errs.username = 'Vui lòng nhập email tài khoản.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(username.trim())) {
      errs.username = 'Email không đúng định dạng.';
    }
    if (!password) {
      errs.password = 'Vui lòng nhập mật khẩu.';
    } else if (password.length < 8) {
      errs.password = 'Mật khẩu cần tối thiểu 8 ký tự.';
    }
    setFieldErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setServerError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      const profile = await login({ username: username.trim(), password });
      const roles = profile?.roles || [];
      const perms = profile?.permissions || [];
      const goDashboard =
        perms.includes('REPORT_VIEW') ||
        roles.some((r) => ['ADMIN', 'HR', 'MANAGER'].includes(r));
      navigate(goDashboard ? '/dashboard' : '/personal', { replace: true });
    } catch (err) {
      setServerError(err.message || 'Tài khoản hoặc mật khẩu chưa đúng. Vui lòng thử lại.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="login-page">
      <div className="login-brand-panel">
        <div className="login-logo-box">
          <img src={logoHrm} alt="Logo HRM" className="login-logo" />
        </div>
        <h2 className="login-brand-title">
          Nhân sự &amp;
          <br />
          Chấm công
        </h2>
        <p className="login-brand-sub">Không gian làm việc nội bộ</p>
        <div className="login-brand-spacer" />
        <hr className="sidebar-divider" />
        <p className="login-brand-footer">HRM · Phiên bản MVP</p>
      </div>

      <main className="login-form-panel">
        <form className="login-form-box" onSubmit={handleSubmit} noValidate>
          <div className="page-header-copy">
            <p className="page-eyebrow">TRUY CẬP HỆ THỐNG</p>
            <h1 className="page-title">Đăng nhập</h1>
            <p className="page-subtitle">Sử dụng tài khoản do doanh nghiệp cung cấp.</p>
          </div>

          {serverError && <Banner variant="danger">{serverError}</Banner>}

          <Input
            label="Tài khoản"
            type="email"
            required
            placeholder="anh.le@hrm.vn"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            error={fieldErrors.username}
            autoComplete="username"
          />

          <Input
            label="Mật khẩu"
            type="password"
            required
            placeholder="••••••••••••"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            error={fieldErrors.password}
            autoComplete="current-password"
          />

          <Button type="submit" fullWidth loading={submitting}>
            Đăng nhập
          </Button>

          <p className="muted-note">Không đăng nhập được? Liên hệ quản trị viên nội bộ.</p>

          {USE_MOCK && (
            <div className="login-mock-box">
              <p className="detail-label">Chế độ dữ liệu mẫu (VITE_USE_MOCK=true)</p>
              <p className="muted-note">Chọn nhanh vai trò demo (nhập bất kỳ mật khẩu ≥ 8 ký tự):</p>
              <div className="login-mock-buttons">
                {MOCK_ACCOUNTS.map((acc) => (
                  <Button
                    key={acc.email}
                    variant="secondary"
                    size="sm"
                    onClick={() => {
                      setUsername(acc.email);
                      setPassword('Demo@12345');
                      setFieldErrors({});
                      setServerError('');
                    }}
                  >
                    {acc.label}
                  </Button>
                ))}
              </div>
            </div>
          )}
        </form>
      </main>
    </div>
  );
}
