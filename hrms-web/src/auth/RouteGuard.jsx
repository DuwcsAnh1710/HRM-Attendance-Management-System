import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Button } from '../components/ui/Button';
import { ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { useAuth } from './useAuth';

export function RequireAuth({ children }) {
  const { isAuthenticated, loading, authError, retryAuth, clearSession } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  if (loading) {
    return (
      <div style={{ padding: 'var(--space-10)' }}>
        <LoadingState label="Đang xác thực phiên làm việc..." />
      </div>
    );
  }

  if (!isAuthenticated && authError) {
    return (
      <div className="stack-md" style={{ padding: 'var(--space-10)', maxWidth: '720px', margin: '0 auto' }}>
        <ErrorState
          title="Không kết nối được máy chủ"
          message={authError}
          onRetry={retryAuth}
        />
        <div>
          <Button
            variant="text"
            onClick={() => {
              clearSession();
              navigate('/login', { replace: true });
            }}
          >
            Quay lại trang đăng nhập
          </Button>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return children;
}

export function RequirePermission({ permissions = [], roles = [], children }) {
  const { hasAnyPermission, hasRole } = useAuth();

  const permOk = permissions.length === 0 || hasAnyPermission(permissions);
  const roleOk = roles.length === 0 || roles.some((r) => hasRole(r));

  if (!permOk || !roleOk) {
    return <Navigate to="/403" replace />;
  }

  return children;
}
