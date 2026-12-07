import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ignoreForbidden } from '../api/client';
import { dashboardApi, employeeApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';
import { formatWeekdayBanner, startOfMonthIso, toIsoDate } from '../utils/format';
import './DashboardPage.css';

const STATUS_VI = {
  OPEN: 'Đang làm việc',
  COMPLETED: 'Hoàn tất',
  ABSENT: 'Vắng mặt',
  REVIEW_REQUIRED: 'Cần xem xét',
};

export function DashboardPage() {
  const { primaryRole, hasPermission } = useAuth();
  const isManagerView = primaryRole === 'MANAGER';
  const canReadEmp = hasPermission('EMPLOYEE_READ');

  const [from, setFrom] = useState(() => startOfMonthIso());
  const [to, setTo] = useState(() => toIsoDate());
  const [data, setData] = useState(null);
  const [totalEmployees, setTotalEmployees] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [dashRes, empRes] = await Promise.all([
        isManagerView
          ? dashboardApi.manager({ from, to, top: 10 })
          : dashboardApi.hr({ from, to }),
        canReadEmp
          ? ignoreForbidden(employeeApi.search({ page: 0, size: 1 }), null)
          : Promise.resolve(null),
      ]);
      setData(dashRes);
      if (empRes && typeof empRes.totalElements === 'number') {
        setTotalEmployees(empRes.totalElements);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải dữ liệu tổng quan.');
    } finally {
      setLoading(false);
    }
  }, [from, to, isManagerView, canReadEmp]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const statusMap = Object.fromEntries(
    (data?.attendanceByStatus || []).map((s) => [s.status, Number(s.count || 0)]),
  );
  const presentCount = USE_MOCK
    ? data?.presentToday ?? 0
    : (statusMap.OPEN || 0) + (statusMap.COMPLETED || 0);
  const absentOrReviewCount = USE_MOCK
    ? Math.max(0, (data?.activeEmployees || 0) - (data?.presentToday || 0))
    : (statusMap.ABSENT || 0) + (statusMap.REVIEW_REQUIRED || 0);

  const headcountTotal = (data?.headcounts || []).reduce(
    (sum, h) => sum + Number(h.activeEmployees || 0),
    0,
  );
  const empHeadline = USE_MOCK
    ? data?.totalEmployees ?? 0
    : totalEmployees ?? (headcountTotal || '—');
  const pendingLeaves = Number(data?.pendingLeaveApprovals || 0);
  const pendingAdj = Number(data?.pendingAdjustmentApprovals || 0);

  const dailySeries = !USE_MOCK && Array.isArray(data?.dailySeries) ? data.dailySeries.slice(-7) : [];
  const formatDayLabel = (iso) => {
    if (!iso || typeof iso !== 'string') return '—';
    const parts = iso.split('-');
    return parts.length === 3 ? `${parts[2]}/${parts[1]}` : iso;
  };

  const barItems = USE_MOCK
    ? (data?.weeklySeries || []).map((d) => ({ label: d.label, value: d.count }))
    : dailySeries.length > 0
      ? dailySeries.map((d) => ({
          label: formatDayLabel(d.workDate),
          value: Number(d.checkedInCount || 0),
        }))
      : (data?.headcounts || []).length > 0
        ? data.headcounts.map((h) => ({
            label: h.departmentName,
            value: Number(h.activeEmployees || 0),
          }))
        : (data?.attendanceByStatus || []).map((s) => ({
            label: STATUS_VI[s.status] || s.status,
            value: Number(s.count || 0),
          }));

  const maxBar = Math.max(1, ...barItems.map((b) => b.value));

  const reviewRows = USE_MOCK
    ? [
        {
          id: 'r1',
          employeeCode: 'NV0024',
          fullName: 'Nguyễn Hoàng Nam',
          department: 'Kỹ thuật',
          detail: '08:16',
          badgeStatus: 'REVIEW_REQUIRED',
          badgeLabel: 'Đi muộn 16 phút',
        },
        {
          id: 'r2',
          employeeCode: 'NV0041',
          fullName: 'Trần Thu Hà',
          department: 'Kỹ thuật',
          detail: '08:05',
          badgeStatus: 'REVIEW_REQUIRED',
          badgeLabel: 'Đi muộn 5 phút',
        },
      ]
    : (data?.lateArrivalsTop || []).map((item, idx) => ({
        id: `${item.employeeCode}-${idx}`,
        employeeCode: item.employeeCode,
        fullName: item.fullName,
        department: '—',
        detail: `${item.lateDays} ngày đi muộn`,
        badgeStatus: 'REVIEW_REQUIRED',
        badgeLabel: `Đi muộn ${item.lateDays} ngày`,
      }));

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">{formatWeekdayBanner()}</p>
          <h1 className="page-title">Nhịp làm việc hôm nay</h1>
          <p className="page-subtitle">
            {isManagerView
              ? 'Theo dõi tình hình chấm công và đơn chờ xử lý trong phạm vi quản lý.'
              : 'Tình hình nhân sự và chấm công toàn doanh nghiệp.'}
          </p>
        </div>

        <div className="page-actions">
          <Input
            label="Từ ngày"
            type="date"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
          />
          <Input
            label="Đến ngày"
            type="date"
            value={to}
            onChange={(e) => setTo(e.target.value)}
          />
        </div>
      </div>

      {loading && <LoadingState label="Đang tải số liệu tổng quan..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadDashboard} />}

      {!loading && !error && data && (
        <>
          <section className="kpi-strip" aria-label="Số liệu tóm tắt">
            <div className="kpi-item">
              <span className="kpi-label">Nhân viên</span>
              <span className="kpi-value">{empHeadline}</span>
              <span className="kpi-sub">
                {headcountTotal > 0 ? `${headcountTotal} đang làm việc` : 'Tổng hồ sơ hệ thống'}
              </span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Bản ghi chấm công</span>
              <span className="kpi-value">{presentCount}</span>
              <span className="kpi-sub">
                {USE_MOCK ? `Trong đó ${data.lateToday ?? 0} đi muộn` : 'Đang làm & hoàn tất trong kỳ'}
              </span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Vắng / Cần xem xét</span>
              <span className="kpi-value">{absentOrReviewCount}</span>
              <span className="kpi-sub">Theo bộ lọc ngày hiện tại</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Đơn chờ xử lý</span>
              <span className="kpi-value">{String(pendingLeaves).padStart(2, '0')}</span>
              <span className="kpi-sub">
                {pendingAdj > 0 ? `+ ${pendingAdj} điều chỉnh công` : 'Cần được xem xét'}
              </span>
            </div>
          </section>

          <div className="dashboard-grid">
            <section className="card">
              <div className="section-header">
                <div>
                  <h2 className="section-title">
                    {USE_MOCK
                      ? 'Có mặt trong tuần'
                      : dailySeries.length > 0
                        ? 'Số người chấm công 7 ngày gần đây'
                        : (data.headcounts || []).length > 0
                          ? 'Nhân sự theo phòng ban'
                          : 'Chấm công theo trạng thái'}
                  </h2>
                  <p className="muted-note">
                    {USE_MOCK
                      ? 'Số người đã check-in gần đây (dữ liệu mẫu)'
                      : `Thống kê từ ${from} đến ${to}`}
                  </p>
                </div>
              </div>

              {barItems.length === 0 ? (
                <EmptyState
                  title="Chưa có dữ liệu biểu đồ"
                  description="Chưa ghi nhận nhân sự theo phòng ban hoặc bản ghi chấm công trong khoảng thời gian này."
                />
              ) : (
                <div className="chart-bars" role="list" aria-label="Biểu đồ thống kê">
                  {barItems.map((bar) => {
                    const heightPx = Math.max(12, Math.round((bar.value / maxBar) * 128));
                    return (
                      <div key={bar.label} className="chart-bar-col" role="listitem">
                        <span className="chart-bar-val">{bar.value}</span>
                        <div
                          className="chart-bar-rect"
                          style={{ height: `${heightPx}px` }}
                          aria-hidden="true"
                        />
                        <span className="chart-bar-label">{bar.label}</span>
                      </div>
                    );
                  })}
                </div>
              )}
            </section>

            <aside className="card-soft attention-card">
              <h2 className="attention-heading">Cần chú ý</h2>
              <p className="attention-count">
                {String(pendingLeaves).padStart(2, '0')} đơn nghỉ đang chờ xử lý
              </p>
              <p className="muted-note">
                Mở từng đơn để kiểm tra thời gian và người gửi trước khi quyết định.
              </p>
              <Link to="/approval">
                <Button>Xem đơn chờ xử lý</Button>
              </Link>
              <hr className="sidebar-divider" />
              <p style={{ fontWeight: 500, fontSize: '13px' }}>Chấm công cá nhân của bạn</p>
              <Link to="/clock">
                <Button variant="text">Mở chấm công của tôi</Button>
              </Link>
            </aside>
          </div>

          <section className="stack-md">
            <div className="section-header" style={{ marginBottom: 0 }}>
              <h2 className="section-title">Chấm công cần xem xét</h2>
              <Link to="/attendance">
                <Button variant="secondary">Xem tất cả</Button>
              </Link>
            </div>

            {reviewRows.length === 0 ? (
              <EmptyState
                title="Không có trường hợp cần xem xét"
                description="Không ghi nhận nhân viên đi muộn trong khoảng thời gian đã chọn."
              />
            ) : (
              <Table
                rowKey={(r) => r.id}
                rows={reviewRows}
                columns={[
                  {
                    key: 'employee',
                    label: 'Nhân viên',
                    render: (r) => (
                      <div>
                        <div style={{ fontWeight: 500 }}>{r.fullName}</div>
                        <div className="muted-note">{r.employeeCode}</div>
                      </div>
                    ),
                  },
                  { key: 'department', label: 'Phòng ban' },
                  { key: 'detail', label: 'Chi tiết' },
                  {
                    key: 'status',
                    label: 'Ghi nhận',
                    render: (r) => (
                      <StatusBadge status={r.badgeStatus} labelOverride={r.badgeLabel} />
                    ),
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
