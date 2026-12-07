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
};

export function StatusBadge({ status, labelOverride }) {
  const entry = STATUS_MAP[status] || { label: status || '—', variant: 'neutral' };
  return <Badge variant={entry.variant}>{labelOverride || entry.label}</Badge>;
}
