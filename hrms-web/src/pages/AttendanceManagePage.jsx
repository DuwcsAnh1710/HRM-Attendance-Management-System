import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { attendanceApi, dashboardApi, departmentApi, reportApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Icon } from '../components/ui/Icon';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';
import {
  formatDate,
  formatDateTime,
  formatDurationMinutes,
  formatTime,
  startOfMonthIso,
  toIsoDate,
} from '../utils/format';

export function AttendanceManagePage() {
  const { primaryRole, hasPermission } = useAuth();
  const isManager = primaryRole === 'MANAGER';
  const canApproveAdj = hasPermission('ATTENDANCE_ADJUST_APPROVE');
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const canExportReport = hasPermission('REPORT_VIEW');

  const [from, setFrom] = useState(() => startOfMonthIso());
  const [to, setTo] = useState(() => toIsoDate());
  const [exportMonth, setExportMonth] = useState(() => startOfMonthIso().slice(0, 7));
  const [exporting, setExporting] = useState(false);
  const [exportErr, setExportErr] = useState('');
  const [keyword, setKeyword] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [filterType, setFilterType] = useState('');
  const [page, setPage] = useState(0);

  const [departments, setDepartments] = useState([]);
  const [dash, setDash] = useState(null);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [adjustments, setAdjustments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [detailRow, setDetailRow] = useState(null);
  const [adjTarget, setAdjTarget] = useState(null);
  const [adjDecision, setAdjDecision] = useState('APPROVED');
  const [adjComments, setAdjComments] = useState('');
  const [adjErr, setAdjErr] = useState('');
  const [adjSaving, setAdjSaving] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [deptRes, dashRes, manageRes, adjRes] = await Promise.all([
        canReadDept
          ? ignoreForbidden(departmentApi.search({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
        isManager
          ? dashboardApi.manager({ from, to, top: 20 })
          : dashboardApi.hr({ from, to }),
        attendanceApi.manage({
          from,
          to,
          keyword: keyword.trim() || undefined,
          departmentId: !isManager && departmentId ? departmentId : undefined,
          filter: filterType || undefined,
          page,
          size: 20,
        }),
        !USE_MOCK && canApproveAdj
          ? ignoreForbidden(attendanceApi.pendingAdjustments({ page: 0, size: 20 }), { content: [] })
          : Promise.resolve({ content: [] }),
      ]);
      setDepartments(deptRes?.content || []);
      setDash(dashRes);
      if (USE_MOCK) {
        const list = Array.isArray(manageRes) ? manageRes : [];
        setRows(list);
        setTotalElements(list.length);
        setTotalPages(1);
      } else {
        const content = manageRes?.content || [];
        setRows(content);
        setTotalElements(manageRes?.totalElements ?? content.length);
        setTotalPages(manageRes?.totalPages ?? 1);
      }
      setAdjustments(adjRes?.content || []);
    } catch (err) {
      setError(err.message || 'Không thể tải dữ liệu quản lý chấm công.');
    } finally {
      setLoading(false);
    }
  }, [from, to, keyword, departmentId, filterType, page, canReadDept, isManager, canApproveAdj]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleDecideAdjustment = async (e) => {
    e.preventDefault();
    if (!adjTarget) return;
    setAdjErr('');
    setAdjSaving(true);
    try {
      await attendanceApi.decideAdjustment(adjTarget.adjustmentId, {
        decision: adjDecision,
        comments: adjComments.trim() || null,
      });
      setBanner(
        `Đã ${adjDecision === 'APPROVED' ? 'phê duyệt' : 'từ chối'} yêu cầu điều chỉnh chấm công.`,
      );
      setAdjTarget(null);
      setAdjComments('');
      loadData();
    } catch (err) {
      setAdjErr(err.message || 'Không thể xử lý yêu cầu điều chỉnh.');
    } finally {
      setAdjSaving(false);
    }
  };

  const handleExportCsv = async () => {
    setExportErr('');
    setExporting(true);
    try {
      const month = exportMonth || from.slice(0, 7);
      const filename = await reportApi.exportAttendance({
        month,
        departmentId: !isManager && departmentId ? departmentId : undefined,
      });
      setBanner(`Đã tải xuống báo cáo chấm công (${filename}).`);
    } catch (err) {
      setExportErr(err.message || 'Không thể xuất báo cáo chấm công CSV.');
    } finally {
      setExporting(false);
    }
  };

  const deptMap = Object.fromEntries(
    departments.map((d) => [d.departmentId, d.departmentName]),
  );
  const statusMap = Object.fromEntries(
    (dash?.attendanceByStatus || []).map((s) => [s.status, Number(s.count || 0)]),
  );

  const presentTotal = USE_MOCK
    ? rows.length
    : (statusMap.OPEN || 0) + (statusMap.COMPLETED || 0) + (statusMap.REVIEW_REQUIRED || 0);
  const lateTotal = USE_MOCK
    ? rows.filter((r) => r.lateMinutes > 0).length
    : (dash?.lateArrivalsTop || []).reduce((sum, x) => sum + Number(x.lateDays || 0), 0);
  const earlyTotal = rows.filter((r) => r.earlyLeaveMinutes > 0).length;
  const missingOutTotal = USE_MOCK
    ? rows.filter((r) => !r.lastCheckOut).length
    : (statusMap.OPEN || 0) + (statusMap.REVIEW_REQUIRED || 0);

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / CHẤM CÔNG</p>
          <h1 className="page-title">Chấm công nhân viên</h1>
          <p className="page-subtitle">
            {isManager
              ? 'Theo dõi bản ghi chấm công và duyệt điều chỉnh trong phòng ban của bạn.'
              : 'Xem bản ghi chấm công toàn doanh nghiệp và các trường hợp đi muộn, về sớm.'}
          </p>
        </div>
        <div className="page-actions">
          {!USE_MOCK && (
            <>
              <Input
                label="Từ ngày"
                type="date"
                value={from}
                onChange={(e) => {
                  setFrom(e.target.value);
                  setPage(0);
                }}
              />
              <Input
                label="Đến ngày"
                type="date"
                value={to}
                onChange={(e) => {
                  setTo(e.target.value);
                  setPage(0);
                }}
              />
            </>
          )}
          {canExportReport && (
            <>
              <Input
                label="Tháng xuất CSV"
                type="month"
                value={exportMonth}
                onChange={(e) => setExportMonth(e.target.value)}
              />
              <Button variant="secondary" loading={exporting} onClick={handleExportCsv}>
                <Icon name="download" size={16} />
                <span>Tải CSV</span>
              </Button>
            </>
          )}
        </div>
      </div>

      {exportErr && <Banner variant="danger">{exportErr}</Banner>}
      {banner && <Banner variant="success">{banner}</Banner>}
      {loading && <LoadingState label="Đang tải dữ liệu chấm công..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadData} />}

      {!loading && !error && (
        <>
          <section className="kpi-strip" aria-label="Tổng hợp chấm công">
            <div className="kpi-item">
              <span className="kpi-label">Đã ghi nhận</span>
              <span className="kpi-value">{presentTotal}</span>
              <span className="kpi-sub">Bản ghi trong kỳ</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Đi muộn</span>
              <span className="kpi-value">{lateTotal}</span>
              <span className="kpi-sub">Lượt đi muộn</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Về sớm (trang hiện tại)</span>
              <span className="kpi-value">{earlyTotal}</span>
              <span className="kpi-sub">Theo bộ lọc hiện tại</span>
            </div>
            <div className="kpi-item">
              <span className="kpi-label">Chưa check-out / Cần xem xét</span>
              <span className="kpi-value">{missingOutTotal}</span>
              <span className="kpi-sub">OPEN &amp; REVIEW_REQUIRED</span>
            </div>
          </section>

          <div className="card">
            <div className="filter-bar" style={{ marginBottom: 0 }}>
              <div className="filter-field filter-field--search">
                <Input
                  label="Tìm nhân viên"
                  placeholder="Nhập tên, mã NV hoặc email..."
                  value={keyword}
                  onChange={(e) => {
                    setKeyword(e.target.value);
                    setPage(0);
                  }}
                />
              </div>
              {!isManager && (
                <div className="filter-field">
                  <Select
                    label="Phòng ban"
                    value={departmentId}
                    onChange={(e) => {
                      setDepartmentId(e.target.value);
                      setPage(0);
                    }}
                  >
                    <option value="">Tất cả phòng ban</option>
                    {departments.map((d) => (
                      <option key={d.departmentId} value={d.departmentId}>
                        {d.departmentName}
                      </option>
                    ))}
                  </Select>
                </div>
              )}
              <div className="filter-field">
                <Select
                  label="Tình trạng"
                  value={filterType}
                  onChange={(e) => {
                    setFilterType(e.target.value);
                    setPage(0);
                  }}
                >
                  <option value="">Tất cả</option>
                  <option value="LATE">Đi muộn</option>
                  <option value="EARLY">Về sớm</option>
                  <option value="MISSING_OUT">Thiếu check-out</option>
                </Select>
              </div>
            </div>
          </div>

          {rows.length === 0 ? (
            <EmptyState
              title="Không có bản ghi phù hợp"
              description="Thử thay đổi khoảng ngày, phòng ban hoặc tình trạng chấm công."
            />
          ) : (
            <Table
              rowKey={(r) => r.attendanceId}
              rows={rows}
              pagination={
                USE_MOCK ? null : { page, totalPages, totalElements, onPageChange: setPage }
              }
              columns={[
                {
                  key: 'employeeName',
                  label: 'Nhân viên / Ngày',
                  render: (r) => (
                    <div>
                      <div style={{ fontWeight: 500 }}>{r.employeeName || '—'}</div>
                      <div className="muted-note">
                        {r.employeeCode || '—'}
                        {r.departmentName ? ` · ${r.departmentName}` : ''} · {formatDate(r.workDate)}
                      </div>
                    </div>
                  ),
                },
                {
                  key: 'firstCheckIn',
                  label: 'Check-in',
                  render: (r) => formatTime(r.firstCheckIn),
                },
                {
                  key: 'lastCheckOut',
                  label: 'Check-out',
                  render: (r) => formatTime(r.lastCheckOut),
                },
                {
                  key: 'totalWorkMinutes',
                  label: 'Thời gian',
                  render: (r) => formatDurationMinutes(r.totalWorkMinutes),
                },
                {
                  key: 'status',
                  label: 'Trạng thái',
                  render: (r) => (
                    <div className="row-actions">
                      <StatusBadge status={r.status} />
                      {r.lateMinutes > 0 && (
                        <Badge variant="warning">Muộn {r.lateMinutes}p</Badge>
                      )}
                      {r.earlyLeaveMinutes > 0 && (
                        <Badge variant="warning">Sớm {r.earlyLeaveMinutes}p</Badge>
                      )}
                    </div>
                  ),
                },
                {
                  key: 'actions',
                  label: 'Thao tác',
                  render: (r) => (
                    <Button variant="secondary" size="sm" onClick={() => setDetailRow(r)}>
                      Chi tiết
                    </Button>
                  ),
                },
              ]}
            />
          )}

          {!USE_MOCK && canApproveAdj && (
            <section className="stack-md">
              <h2 className="section-title">Yêu cầu điều chỉnh chấm công chờ duyệt</h2>
              {adjustments.length === 0 ? (
                <EmptyState
                  title="Không có yêu cầu điều chỉnh chờ duyệt"
                  description="Hiện chưa có đơn điều chỉnh giờ chấm công nào cần xử lý."
                />
              ) : (
                <Table
                  rowKey={(r) => r.adjustmentId}
                  rows={adjustments}
                  columns={[
                    {
                      key: 'employee',
                      label: 'Nhân viên / Ngày công',
                      render: (r) => (
                        <div>
                          <div style={{ fontWeight: 500 }}>{r.employeeName || r.employeeId}</div>
                          <div className="muted-note">
                            {r.employeeCode || '—'}
                            {r.workDate ? ` · ${formatDate(r.workDate)}` : ''}
                          </div>
                        </div>
                      ),
                    },
                    {
                      key: 'requestedCheckIn',
                      label: 'Check-in đề xuất',
                      render: (r) => formatDateTime(r.requestedCheckIn),
                    },
                    {
                      key: 'requestedCheckOut',
                      label: 'Check-out đề xuất',
                      render: (r) => formatDateTime(r.requestedCheckOut),
                    },
                    { key: 'reason', label: 'Lý do' },
                    {
                      key: 'status',
                      label: 'Trạng thái',
                      render: (r) => <StatusBadge status={r.status} />,
                    },
                    {
                      key: 'actions',
                      label: 'Xử lý',
                      render: (r) => (
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={() => {
                            setAdjTarget(r);
                            setAdjDecision('APPROVED');
                            setAdjComments('');
                            setAdjErr('');
                          }}
                        >
                          Xem xét
                        </Button>
                      ),
                    },
                  ]}
                />
              )}
            </section>
          )}
        </>
      )}

      <Modal
        open={Boolean(detailRow)}
        onClose={() => setDetailRow(null)}
        eyebrow="HRM / ATTDETAIL"
        title="Chi tiết chấm công"
        subtitle={
          detailRow
            ? `${detailRow.employeeName} · ${detailRow.employeeCode} · ${detailRow.departmentName || deptMap[detailRow.departmentId] || '—'}`
            : ''
        }
        footer={<Button onClick={() => setDetailRow(null)}>Đóng</Button>}
      >
        {detailRow && (
          <div className="stack-md">
            <div className="row-actions">
              <StatusBadge status={detailRow.status} />
              {detailRow.lateMinutes > 0 && (
                <Badge variant="warning">Đi muộn {detailRow.lateMinutes} phút</Badge>
              )}
              {detailRow.earlyLeaveMinutes > 0 && (
                <Badge variant="warning">Về sớm {detailRow.earlyLeaveMinutes} phút</Badge>
              )}
            </div>
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Ngày làm việc</span>
                <span className="detail-value">{formatDate(detailRow.workDate)}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Ca làm việc</span>
                <span className="detail-value">
                  {detailRow.shiftName ? `${detailRow.shiftName} (${detailRow.shiftCode})` : '08:00–17:00'}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Check-in / Check-out</span>
                <span className="detail-value">
                  {formatTime(detailRow.firstCheckIn)} / {formatTime(detailRow.lastCheckOut)}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Tổng thời gian</span>
                <span className="detail-value">
                  {formatDurationMinutes(detailRow.totalWorkMinutes)}
                </span>
              </div>
            </div>
            {detailRow.note && <p className="muted-note">Ghi chú: {detailRow.note}</p>}
            <p className="muted-note">
              Cách tính: Giờ check-out trừ giờ check-in theo giờ máy chủ Asia/Ho_Chi_Minh.
            </p>
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(adjTarget)}
        onClose={() => setAdjTarget(null)}
        eyebrow="ĐIỀU CHỈNH CHẤM CÔNG"
        title="Xử lý yêu cầu điều chỉnh"
        subtitle={
          adjTarget
            ? `${adjTarget.employeeName || adjTarget.employeeId}${adjTarget.workDate ? ` · ${formatDate(adjTarget.workDate)}` : ''}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setAdjTarget(null)}>
              Hủy
            </Button>
            <Button type="submit" form="adj-decision-form" loading={adjSaving}>
              Xác nhận quyết định
            </Button>
          </>
        }
      >
        <form id="adj-decision-form" className="stack-md" onSubmit={handleDecideAdjustment}>
          {adjErr && <Banner variant="danger">{adjErr}</Banner>}
          <Select
            label="Quyết định"
            required
            value={adjDecision}
            onChange={(e) => setAdjDecision(e.target.value)}
          >
            <option value="APPROVED">Phê duyệt</option>
            <option value="REJECTED">Từ chối</option>
          </Select>
          <Textarea
            label="Ghi chú xử lý"
            value={adjComments}
            onChange={(e) => setAdjComments(e.target.value)}
            placeholder="Nhập lý do hoặc nhận xét..."
          />
        </form>
      </Modal>
    </div>
  );
}
