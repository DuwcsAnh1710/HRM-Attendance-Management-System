import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { departmentApi, leaveApi, reportApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Icon } from '../components/ui/Icon';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';
import { formatDate, formatDateDot, formatDateTime } from '../utils/format';

const STATUS_TABS = [
  { key: 'PENDING', label: 'Chờ duyệt' },
  { key: 'APPROVED', label: 'Đã duyệt' },
  { key: 'REJECTED', label: 'Từ chối' },
  { key: 'ALL', label: 'Tất cả' },
];

export function LeaveApprovalPage() {
  const { user, primaryRole, hasPermission } = useAuth();
  const canApprove = hasPermission('LEAVE_APPROVE');
  const canExportReport = hasPermission('REPORT_VIEW');
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const isManager = primaryRole === 'MANAGER';

  const [statusTab, setStatusTab] = useState('PENDING');
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [departments, setDepartments] = useState([]);
  const [exportYear, setExportYear] = useState(() => String(new Date().getFullYear()));
  const [exportDeptId, setExportDeptId] = useState('');
  const [exporting, setExporting] = useState(false);
  const [exportBanner, setExportBanner] = useState('');
  const [exportErr, setExportErr] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [reviewRow, setReviewRow] = useState(null);
  const [modalStep, setModalStep] = useState('review'); // 'review' | 'approveConfirm' | 'rejectForm' | 'result'
  const [rejectReason, setRejectReason] = useState('');
  const [rejectErr, setRejectErr] = useState('');
  const [decisionErr, setDecisionErr] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [resultInfo, setResultInfo] = useState(null);

  const loadData = useCallback(async () => {
    if (!canApprove) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const res = USE_MOCK
        ? await leaveApi.pending({ page, size: 20 })
        : await leaveApi.manage({ status: statusTab, page, size: 20 });
      const content = res?.content || [];
      setRows(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách đơn nghỉ phép.');
    } finally {
      setLoading(false);
    }
  }, [canApprove, statusTab, page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    if (!canExportReport || !canReadDept || isManager) return;
    ignoreForbidden(departmentApi.search({ page: 0, size: 100 }), { content: [] }).then((res) => {
      setDepartments(res?.content || []);
    });
  }, [canExportReport, canReadDept, isManager]);

  const handleExportLeaves = async () => {
    setExportErr('');
    setExportBanner('');
    const yearNum = Number(exportYear);
    if (!Number.isInteger(yearNum) || yearNum < 2000 || yearNum > 2200) {
      setExportErr('Năm xuất báo cáo cần nằm trong khoảng 2000–2200.');
      return;
    }
    setExporting(true);
    try {
      const filename = await reportApi.exportLeaves({
        year: yearNum,
        departmentId: !isManager && exportDeptId ? exportDeptId : undefined,
      });
      setExportBanner(`Đã tải xuống báo cáo nghỉ phép (${filename}).`);
    } catch (err) {
      setExportErr(err.message || 'Không thể xuất báo cáo nghỉ phép CSV.');
    } finally {
      setExporting(false);
    }
  };

  const openReview = (row) => {
    setReviewRow(row);
    setModalStep('review');
    setRejectReason('');
    setRejectErr('');
    setDecisionErr('');
    setResultInfo(null);
  };

  const closeModal = () => {
    setReviewRow(null);
    setResultInfo(null);
  };

  const submitDecision = async (decision, comments = null) => {
    if (!reviewRow) return;
    setDecisionErr('');
    setSubmitting(true);
    try {
      await leaveApi.decide(reviewRow.requestId, { decision, comments });
      setResultInfo({
        requestId: reviewRow.requestId,
        decision,
        actor: user?.fullName || 'Người xử lý',
        date: formatDateDot(new Date()),
      });
      setModalStep('result');
      loadData();
    } catch (err) {
      setDecisionErr(err.message || 'Không thể xử lý đơn nghỉ phép.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRejectSubmit = (e) => {
    e.preventDefault();
    if (!rejectReason.trim()) {
      setRejectErr('Vui lòng nhập lý do từ chối.');
      return;
    }
    setRejectErr('');
    submitDecision('REJECTED', rejectReason.trim());
  };

  const isOwnLeave = reviewRow && reviewRow.employeeId === user?.employeeId;
  const senderName = (row) => row?.employeeName || row?.employeeId || '—';

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / NGHỈ PHÉP</p>
          <h1 className="page-title">Xử lý đơn nghỉ phép</h1>
          <p className="page-subtitle">
            Kiểm tra thời gian và lý do trước khi phê duyệt hoặc từ chối · {String(totalElements).padStart(2, '0')} đơn
          </p>
        </div>
        {canExportReport && (
          <div className="page-actions">
            <Input
              label="Năm xuất CSV"
              type="number"
              min={2000}
              max={2200}
              value={exportYear}
              onChange={(e) => setExportYear(e.target.value)}
            />
            {!isManager && departments.length > 0 && (
              <Select
                label="Phòng ban xuất"
                value={exportDeptId}
                onChange={(e) => setExportDeptId(e.target.value)}
              >
                <option value="">Tất cả phòng ban</option>
                {departments.map((d) => (
                  <option key={d.departmentId} value={d.departmentId}>
                    {d.departmentName}
                  </option>
                ))}
              </Select>
            )}
            <Button variant="secondary" loading={exporting} onClick={handleExportLeaves}>
              <Icon name="download" size={16} />
              <span>Tải CSV</span>
            </Button>
          </div>
        )}
      </div>

      {exportErr && <Banner variant="danger">{exportErr}</Banner>}
      {exportBanner && <Banner variant="success">{exportBanner}</Banner>}

      {!canApprove ? (
        <Banner variant="warning">
          Vai trò hiện tại không có quyền LEAVE_APPROVE trong backend seed (chỉ Admin và Manager có quyền duyệt đơn nghỉ phép).
        </Banner>
      ) : (
        <>
          {!USE_MOCK && (
            <div className="tab-strip" role="tablist" aria-label="Lọc trạng thái đơn nghỉ">
              {STATUS_TABS.map((tab) => (
                <button
                  key={tab.key}
                  type="button"
                  role="tab"
                  aria-selected={statusTab === tab.key}
                  className={`tab-link ${statusTab === tab.key ? 'tab-link--active' : ''}`}
                  onClick={() => {
                    setStatusTab(tab.key);
                    setPage(0);
                  }}
                >
                  {tab.label}
                </button>
              ))}
            </div>
          )}

          {loading && <LoadingState label="Đang tải danh sách đơn nghỉ phép..." />}
          {!loading && error && <ErrorState message={error} onRetry={loadData} />}

          {!loading && !error && rows.length === 0 && (
            <EmptyState
              title="Không có đơn nghỉ phù hợp"
              description="Chưa ghi nhận đơn nghỉ phép nào trong trạng thái đang chọn."
            />
          )}

          {!loading && !error && rows.length > 0 && (
            <>
              <Table
                rowKey={(r) => r.requestId}
                rows={rows}
                pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
                columns={[
                  {
                    key: 'employee',
                    label: 'Người gửi',
                    render: (r) => {
                      const own = r.employeeId === user?.employeeId;
                      return (
                        <div>
                          <div style={{ fontWeight: 500 }}>
                            {senderName(r)} {own ? '(Bạn)' : ''}
                          </div>
                          <div className="muted-note">
                            {r.employeeCode || r.requestId}
                            {r.departmentName ? ` · ${r.departmentName}` : ''}
                          </div>
                        </div>
                      );
                    },
                  },
                  {
                    key: 'dates',
                    label: 'Thời gian',
                    render: (r) =>
                      `${formatDate(r.startDate)} – ${formatDate(r.endDate)} (${r.totalDays ?? '—'} ngày)`,
                  },
                  {
                    key: 'typeName',
                    label: 'Loại nghỉ',
                    render: (r) => r.typeName || r.typeCode,
                  },
                  {
                    key: 'status',
                    label: 'Trạng thái',
                    render: (r) => <StatusBadge status={r.status} />,
                  },
                  {
                    key: 'approver',
                    label: 'Người xử lý',
                    render: (r) =>
                      r.approverName ? (
                        <div>
                          <div>{r.approverName}</div>
                          {r.decidedAt && (
                            <div className="muted-note">{formatDate(r.decidedAt)}</div>
                          )}
                        </div>
                      ) : (
                        '—'
                      ),
                  },
                  {
                    key: 'actions',
                    label: 'Thao tác',
                    render: (r) => (
                      <Button variant="secondary" size="sm" onClick={() => openReview(r)}>
                        {r.status === 'PENDING' && r.employeeId !== user?.employeeId ? 'Xem xét' : 'Chi tiết'}
                      </Button>
                    ),
                  },
                ]}
              />
              <p className="muted-note">
                Quy tắc không tự duyệt: Đơn của chính bạn được chuyển cho người có thẩm quyền khác xử lý.
              </p>
            </>
          )}
        </>
      )}

      <Modal
        open={Boolean(reviewRow)}
        onClose={closeModal}
        eyebrow={
          modalStep === 'result'
            ? 'HOÀN TẤT XỬ LÝ'
            : isOwnLeave
              ? 'ĐƠN NGHỈ CỦA BẠN'
              : 'XEM XÉT ĐƠN NGHỈ'
        }
        title={
          modalStep === 'approveConfirm'
            ? `Phê duyệt đơn ${reviewRow?.requestId}?`
            : modalStep === 'rejectForm'
              ? `Từ chối đơn ${reviewRow?.requestId}`
              : modalStep === 'result'
                ? resultInfo?.decision === 'APPROVED'
                  ? `Đã phê duyệt đơn ${resultInfo?.requestId}`
                  : `Đã từ chối đơn ${resultInfo?.requestId}`
                : isOwnLeave
                  ? 'Đơn nghỉ của bạn'
                  : 'Xem xét đơn nghỉ'
        }
        subtitle={
          reviewRow && modalStep !== 'result'
            ? `${senderName(reviewRow)}${reviewRow.employeeCode ? ` (${reviewRow.employeeCode})` : ''}`
            : ''
        }
        footer={
          reviewRow ? (
            modalStep === 'review' ? (
              reviewRow.status !== 'PENDING' || isOwnLeave ? (
                <Button onClick={closeModal}>Đóng</Button>
              ) : (
                <>
                  <Button variant="secondary" onClick={closeModal}>
                    Đóng
                  </Button>
                  <Button variant="danger" onClick={() => setModalStep('rejectForm')}>
                    Từ chối
                  </Button>
                  <Button onClick={() => setModalStep('approveConfirm')}>Phê duyệt</Button>
                </>
              )
            ) : modalStep === 'approveConfirm' ? (
              <>
                <Button variant="secondary" onClick={() => setModalStep('review')}>
                  Quay lại
                </Button>
                <Button loading={submitting} onClick={() => submitDecision('APPROVED')}>
                  Xác nhận phê duyệt
                </Button>
              </>
            ) : modalStep === 'rejectForm' ? (
              <>
                <Button variant="secondary" onClick={() => setModalStep('review')}>
                  Quay lại
                </Button>
                <Button type="submit" form="reject-leave-form" variant="danger" loading={submitting}>
                  Xác nhận từ chối
                </Button>
              </>
            ) : (
              <Button onClick={closeModal}>Về danh sách</Button>
            )
          ) : null
        }
      >
        {reviewRow && modalStep === 'review' && (
          <div className="stack-md">
            <div>
              {isOwnLeave && reviewRow.status === 'PENDING' ? (
                <Badge variant="neutral">Đơn của bạn · Không tự duyệt</Badge>
              ) : (
                <StatusBadge status={reviewRow.status} />
              )}
            </div>
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Loại nghỉ</span>
                <span className="detail-value">{reviewRow.typeName || reviewRow.typeCode}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Thời gian</span>
                <span className="detail-value">
                  {formatDate(reviewRow.startDate)} – {formatDate(reviewRow.endDate)} ({reviewRow.totalDays ?? '—'} ngày)
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Lý do</span>
                <span className="detail-value">{reviewRow.reason || '—'}</span>
              </div>
              {reviewRow.approverName && (
                <div className="detail-item">
                  <span className="detail-label">Người xử lý</span>
                  <span className="detail-value">
                    {reviewRow.approverName}
                    {reviewRow.decidedAt ? ` · ${formatDateTime(reviewRow.decidedAt)}` : ''}
                  </span>
                </div>
              )}
            </div>
            {reviewRow.decisionComment && (
              <Banner variant={reviewRow.status === 'REJECTED' ? 'danger' : 'info'}>
                Nhận xét: {reviewRow.decisionComment}
              </Banner>
            )}
            {isOwnLeave && reviewRow.status === 'PENDING' && (
              <Banner variant="info">
                Bạn là người tạo đơn nên không có nút phê duyệt hoặc từ chối.
              </Banner>
            )}
          </div>
        )}

        {reviewRow && modalStep === 'approveConfirm' && (
          <div className="stack-md">
            {decisionErr && <Banner variant="danger">{decisionErr}</Banner>}
            <p className="muted-note">
              Sau khi xác nhận, đơn chuyển sang Đã duyệt và ghi nhận bạn là người xử lý.
            </p>
          </div>
        )}

        {reviewRow && modalStep === 'rejectForm' && (
          <form id="reject-leave-form" className="stack-md" onSubmit={handleRejectSubmit} noValidate>
            {decisionErr && <Banner variant="danger">{decisionErr}</Banner>}
            <Textarea
              label="Lý do từ chối"
              required
              placeholder="Nhập lý do từ chối để nhân viên nắm rõ..."
              value={rejectReason}
              onChange={(e) => {
                setRejectReason(e.target.value);
                setRejectErr('');
              }}
              error={rejectErr}
            />
            <p className="muted-note">
              Nhân viên sẽ nhìn thấy nội dung này trong chi tiết đơn.
            </p>
          </form>
        )}

        {modalStep === 'result' && resultInfo && (
          <div className="stack-md">
            <StatusBadge status={resultInfo.decision} />
            <p className="muted-note">
              Người xử lý: {resultInfo.actor} · {resultInfo.date}
            </p>
          </div>
        )}
      </Modal>
    </div>
  );
}
