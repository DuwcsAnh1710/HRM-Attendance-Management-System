import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import './LoginPage.css';

export function ForbiddenPage() {
  const navigate = useNavigate();
  const { isAuthenticated, defaultHomeRoute } = useAuth();

  return (
    <div className="system-state-wrap">
      <main className="system-state-card">
        <p className="page-eyebrow">HRM · PHÂN QUYỀN</p>
        <span className="system-state-code">403</span>
        <h1 className="page-title">Bạn không có quyền truy cập</h1>
        <p className="page-subtitle">
          Trang hoặc dữ liệu này nằm ngoài quyền hiện tại của bạn.
        </p>
        <Button
          onClick={() => navigate(isAuthenticated ? defaultHomeRoute() : '/login', { replace: true })}
        >
          Quay về trang chính
        </Button>
      </main>
    </div>
  );
}

export function NotFoundPage() {
  const navigate = useNavigate();
  const { isAuthenticated, defaultHomeRoute } = useAuth();

  return (
    <div className="system-state-wrap">
      <main className="system-state-card">
        <p className="page-eyebrow">HRM · ĐIỀU HƯỚNG</p>
        <span className="system-state-code">404</span>
        <h1 className="page-title">Không tìm thấy trang</h1>
        <p className="page-subtitle">
          Liên kết có thể không còn tồn tại hoặc đã được thay đổi.
        </p>
        <Button
          onClick={() => navigate(isAuthenticated ? defaultHomeRoute() : '/login', { replace: true })}
        >
          Quay về trang chính
        </Button>
      </main>
    </div>
  );
}

export function ExpiredPage() {
  const navigate = useNavigate();

  return (
    <div className="system-state-wrap">
      <main className="system-state-card">
        <p className="page-eyebrow">HRM · PHIÊN LÀM VIỆC</p>
        <Badge variant="warning">Phiên đã hết hạn</Badge>
        <h1 className="page-title">Vui lòng đăng nhập lại</h1>
        <p className="page-subtitle">
          Phiên làm việc đã kết thúc. Dữ liệu đã lưu vẫn được giữ nguyên.
        </p>
        <Button onClick={() => navigate('/login', { replace: true })}>
          Đăng nhập lại
        </Button>
      </main>
    </div>
  );
}
