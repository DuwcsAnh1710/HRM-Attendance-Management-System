import { Button } from './Button';
import './StateBlocks.css';

export function LoadingState({ label = 'Đang tải dữ liệu...' }) {
  return (
    <div className="state-card" role="status" aria-live="polite">
      <p className="state-title">{label}</p>
      <div className="skeleton-line" style={{ maxWidth: '320px' }} />
      <div className="skeleton-line" style={{ maxWidth: '480px' }} />
      <div className="skeleton-line" style={{ maxWidth: '240px' }} />
    </div>
  );
}

export function EmptyState({
  title = 'Chưa có dữ liệu',
  description = 'Không có bản ghi nào phù hợp với điều kiện hiện tại.',
  action = null,
}) {
  return (
    <div className="state-card">
      <p className="state-title">{title}</p>
      <p className="state-desc">{description}</p>
      {action}
    </div>
  );
}

export function ErrorState({
  title = 'Không thể tải dữ liệu',
  message = 'Đã xảy ra lỗi khi kết nối hệ thống.',
  onRetry = null,
}) {
  return (
    <div className="state-card" role="alert">
      <p className="state-title" style={{ color: 'var(--danger)' }}>
        {title}
      </p>
      <p className="state-desc">{message}</p>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          Thử lại
        </Button>
      )}
    </div>
  );
}

export function Banner({ variant = 'info', children, action = null }) {
  return (
    <div
      className={`banner banner--${variant}`}
      role={variant === 'danger' ? 'alert' : 'status'}
      aria-live="polite"
    >
      <div>{children}</div>
      {action}
    </div>
  );
}
