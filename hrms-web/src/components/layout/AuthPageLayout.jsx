import logoHrm from '../../assets/logo-hrm.png';
import '../../pages/LoginPage.css';

export function AuthPageLayout({ children }) {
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
      <main className="login-form-panel">{children}</main>
    </div>
  );
}
