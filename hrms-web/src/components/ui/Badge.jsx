import './Badge.css';

export function Badge({ children, variant = 'neutral', className = '' }) {
  return (
    <span className={`badge badge--${variant} ${className}`.trim()}>
      {children}
    </span>
  );
}

const STATUS_MAP = {
  ACTIVE: { label: 'Đang làm việc', variant: 'success' },
  INACTIVE: { label: 'Tạm ngưng', variant: 'neutral' },
  ON_LEAVE: { label: 'Đang nghỉ phép', variant: 'warning' },
  TERMINATED: { label: 'Đã nghỉ việc', variant: 'danger' },

  PENDING: { label: 'Chờ xử lý', variant: 'warning' },
  APPROVED: { label: 'Đã duyệt', variant: 'success' },
  REJECTED: { label: 'Từ chối', variant: 'danger' },
  CANCELLED: { label: 'Đã hủy', variant: 'neutral' },

  OPEN: { label: 'Đang làm việc', variant: 'warning' },
  COMPLETED: { label: 'Hoàn tất', variant: 'success' },
  ABSENT: { label: 'Vắng mặt', variant: 'danger' },
  REVIEW_REQUIRED: { label: 'Cần xem xét', variant: 'warning' },
  SUCCESS: { label: 'Thành công', variant: 'success' },
  FAILED: { label: 'Thất bại', variant: 'danger' },

  LOCKED: { label: 'Đã khóa', variant: 'warning' },
  REVOKED: { label: 'Đã thu hồi', variant: 'danger' },
  GRANTED: { label: 'Đã đồng ý', variant: 'success' },
  WITHDRAWN: { label: 'Đã rút lại', variant: 'neutral' },
  EXPIRED: { label: 'Hết hạn', variant: 'danger' },
  NONE: { label: 'Chưa đăng ký', variant: 'neutral' },
};

export function StatusBadge({ status, labelOverride }) {
  const entry = STATUS_MAP[status] || { label: status || '—', variant: 'neutral' };
  return <Badge variant={entry.variant}>{labelOverride || entry.label}</Badge>;
}
