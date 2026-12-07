import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ignoreForbidden } from '../api/client';
import { attendanceApi, dashboardApi, leaveApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import {
  formatDate,
  formatDurationMinutes,
  formatLongDateTitle,
  formatTime,
  getGreeting,
} from '../utils/format';
import './DashboardPage.css';

export function PersonalDashboardPage() {
  const { user, hasPermission } = useAuth();
  const canCheckIn = hasPermission('ATTENDANCE_CHECKIN');
  const canReadLeave = hasPermission('LEAVE_READ');
  const [dash, setDash] = useState(null);
  const [attStatus, setAttStatus] = useState(null);
  const [leaves, setLeaves] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [d, statusRes, leaveRes] = await Promise.all([
        dashboardApi.me(),
        canCheckIn
          ? ignoreForbidden(attendanceApi.status(), null)
          : Promise.resolve(null),
        canReadLeave
          ? ignoreForbidden(leaveApi.myRequests(), [])
          : Promise.resolve([]),
      ]);
      setDash(d);
      setAttStatus(statusRes);
      setLeaves((leaveRes || []).slice(0, 5));
    } catch (err) {
      setError(err.message || 'Không thể tải tổng quan cá nhân.');
    } finally {
      setLoading(false);
    }
  }, [canCheckIn, canReadLeave]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const firstName = user?.fullName ? user.fullName.trim().split(/\s+/).slice(-2).join(' ') : 'bạn';
  const todayShift = dash?.todayShifts?.[0];

  const clockHeadline = attStatus?.firstCheckIn
    ? attStatus.lastCheckOut
      ? 'Đã hoàn tất chấm công hôm nay'
      : `Đã check-in lúc ${formatTime(attStatus.firstCheckIn)}`
    : 'Bạn chưa check-in';

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">KHÔNG GIAN CÁ NHÂN</p>
          <h1 className="page-title">
            {getGreeting()}, {firstName}
          </h1>
          <p className="page-subtitle">
            Thông tin làm việc của bạn · {formatLongDateTitle()}
          </p>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải không gian cá nhân..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadData} />}

      {!loading && !error && dash && (
        <>
          <div className="personal-hero-grid">
            <section className="card stack-md">
              <p className="page-eyebrow">HÔM NAY · {formatDate(dash.today).slice(0, 5)}</p>
              <h2 className="personal-clock-time">{clockHeadline}</h2>
              <p className="muted-note">
                {todayShift
                  ? `Ca làm việc: ${todayShift.shiftName} (${formatTime(todayShift.startTime)}–${formatTime(todayShift.endTime)})`
                  : attStatus?.hasAssignmentToday === false
                    ? 'Hôm nay bạn chưa được phân ca làm việc.'
                    : 'Giờ làm tham chiếu: 08:00–17:00'}
              </p>
              <div>
                <Link to="/clock">
                  <Button>
                    {attStatus?.nextAction === 'CHECK_OUT'
                      ? 'Mở chấm công (Check-out)'
                      : 'Mở chấm công của tôi'}
                  </Button>
                </Link>
              </div>
            </section>

            <section className="card-soft stack-sm">
              <p className="page-eyebrow">HỒ SƠ CỦA BẠN</p>
              <p style={{ fontSize: '18px', fontWeight: 600 }}>{user?.fullName}</p>
              <p className="muted-note">Mã nhân viên: {user?.employeeCode}</p>
              <p className="muted-note">Email: {user?.email}</p>
              <div style={{ marginTop: 'var(--space-2)' }}>
                <Link to="/profile">
                  <Button variant="secondary" size="sm">Xem hồ sơ cá nhân</Button>
                </Link>
              </div>
            </section>
          </div>

          <section className="kpi-strip kpi-strip--3" aria-label="Tổng hợp cá nhân">
            <div className="kpi-item">
              <span className="kpi-label">Thời gian làm việc trong kỳ</span>
              <span className="kpi-value">{formatDurationMinutes(dash.totalWorkMinutes)}</span>
              <span className="kpi-sub">Từ {dash.totalWorkDays ?? 0} ngày ghi nhận</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Lần đi muộn</span>
              <span className="kpi-value">{String(dash.lateCount ?? 0).padStart(2, '0')}</span>
              <span className="kpi-sub">Trong tháng hiện tại</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Đơn chờ xử lý</span>
              <span className="kpi-value">
                {String(dash.pendingLeaveRequests ?? 0).padStart(2, '0')}
              </span>
              <span className="kpi-sub">Đơn nghỉ phép chưa duyệt</span>
            </div>
          </section>

          <section className="stack-md">
            <div className="section-header" style={{ marginBottom: 0 }}>
              <h2 className="section-title">Đơn nghỉ gần đây</h2>
              <Link to="/myleave">
                <Button variant="secondary">Xem tất cả</Button>
              </Link>
            </div>

            {leaves.length === 0 ? (
              <EmptyState
                title="Chưa có đơn nghỉ phép nào"
                description="Bạn chưa tạo đơn nghỉ phép nào gần đây."
                action={
                  <Link to="/myleave">
                    <Button variant="secondary" size="sm">Mở nghỉ phép của tôi</Button>
                  </Link>
                }
              />
            ) : (
              <Table
                rowKey={(r) => r.requestId}
                rows={leaves}
                columns={[
                  { key: 'typeName', label: 'Loại nghỉ' },
                  {
                    key: 'dates',
                    label: 'Thời gian',
                    render: (r) => `${formatDate(r.startDate)} – ${formatDate(r.endDate)}`,
                  },
                  {
                    key: 'totalDays',
                    label: 'Số ngày',
                    render: (r) => `${r.totalDays ?? '—'} ngày`,
                  },
                  {
                    key: 'status',
                    label: 'Trạng thái',
                    render: (r) => <StatusBadge status={r.status} />,
                  },
                ]}
              />
            )}
          </section>
        </>
      )}
    </div>
  );
}
