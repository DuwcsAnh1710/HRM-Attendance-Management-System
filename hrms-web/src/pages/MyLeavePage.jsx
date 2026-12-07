import { useCallback, useEffect, useState } from 'react';
import { leaveApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { formatDate, formatDateTime } from '../utils/format';

export function MyLeavePage() {
  const { hasPermission } = useAuth();
  const canRequest = hasPermission('LEAVE_REQUEST');

  const [statusFilter, setStatusFilter] = useState('');
  const [requests, setRequests] = useState([]);
  const [leaveTypes, setLeaveTypes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [createOpen, setCreateOpen] = useState(false);
  const [form, setForm] = useState({
    leaveTypeId: '',
    startDate: '',
    endDate: '',
    startPeriod: 'FULL_DAY',
    endPeriod: 'FULL_DAY',
    reason: '',
    note: '',
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [saving, setSaving] = useState(false);

  const [detailRow, setDetailRow] = useState(null);
  const [cancelingId, setCancelingId] = useState(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [reqs, types] = await Promise.all([
        leaveApi.myRequests(),
        leaveApi.types(),
      ]);
      setRequests(reqs || []);
      setLeaveTypes((types || []).filter((t) => t.status === 'ACTIVE'));
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách đơn nghỉ phép.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filtered = requests.filter((r) => !statusFilter || r.status === statusFilter);

  const openCreateModal = () => {
    setForm({
      leaveTypeId: leaveTypes[0]?.leaveTypeId || '',
      startDate: '',
      endDate: '',
      startPeriod: 'FULL_DAY',
      endPeriod: 'FULL_DAY',
      reason: '',
      note: '',
    });
    setFormErrors({});
    setSubmitErr('');
    setCreateOpen(true);
  };

  const validateCreate = () => {
    const errs = {};
    if (!form.leaveTypeId) errs.leaveTypeId = 'Vui lòng chọn loại nghỉ.';
    if (!form.startDate) errs.startDate = 'Vui lòng chọn ngày bắt đầu.';
    if (!form.endDate) {
      errs.endDate = 'Vui lòng chọn ngày kết thúc.';
    } else if (form.startDate && form.endDate < form.startDate) {
      errs.endDate = 'Không được trước ngày bắt đầu.';
    }
    if (!form.reason.trim()) errs.reason = 'Vui lòng nhập lý do nghỉ phép.';
    setFormErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleCreate = async (e) => {
    e.preventDefault();
    setSubmitErr('');
    if (!validateCreate()) return;

    setSaving(true);
    try {
      const combinedReason = form.note.trim()
        ? `${form.reason.trim()} (Ghi chú: ${form.note.trim()})`
        : form.reason.trim();
      await leaveApi.submit({
        leaveTypeId: form.leaveTypeId,
        startDate: form.startDate,
        endDate: form.endDate,
        startPeriod: form.startPeriod,
        endPeriod: form.endPeriod,
        reason: combinedReason,
        note: form.note.trim(),
      });
      setCreateOpen(false);
      setBanner('Đơn nghỉ phép đã được gửi và đang ở trạng thái Chờ xử lý.');
      loadData();
    } catch (err) {
      setSubmitErr(err.message || 'Không thể gửi đơn nghỉ phép.');
    } finally {
      setSaving(false);
    }
  };

  const handleCancel = async (reqId) => {
    setCancelingId(reqId);
    setError('');
    try {
      await leaveApi.cancel(reqId);
      setBanner('Đã hủy đơn nghỉ phép.');
      setDetailRow(null);
      loadData();
    } catch (err) {
      setBanner('');
      setError(err.message || 'Không thể hủy đơn nghỉ phép.');
    } finally {
      setCancelingId(null);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">CÁ NHÂN / NGHỈ PHÉP</p>
          <h1 className="page-title">Đơn nghỉ phép của tôi</h1>
          <p className="page-subtitle">
            Theo dõi thời gian nghỉ và kết quả xử lý · {String(filtered.length).padStart(2, '0')} đơn nghỉ
          </p>
        </div>
        {canRequest && (
          <div className="page-actions">
            <Button onClick={openCreateModal}>Tạo đơn nghỉ phép</Button>
          </div>
        )}
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}

      <div className="card">
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          <div className="filter-field" style={{ maxWidth: '280px' }}>
            <Select
              label="Lọc theo trạng thái"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
            >
              <option value="">Tất cả trạng thái</option>
              <option value="PENDING">Chờ xử lý</option>
              <option value="APPROVED">Đã duyệt</option>
              <option value="REJECTED">Từ chối</option>
              <option value="CANCELLED">Đã hủy</option>
            </Select>
          </div>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải đơn nghỉ phép..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadData} />}

      {!loading && !error && filtered.length === 0 && (
        <EmptyState
          title="Chưa có đơn nghỉ phép"
          description="Không có đơn nghỉ phép nào phù hợp với bộ lọc hiện tại."
          action={canRequest ? <Button onClick={openCreateModal}>Tạo đơn nghỉ phép</Button> : null}
        />
      )}

      {!loading && !error && filtered.length > 0 && (
        <>
          <Table
            rowKey={(r) => r.requestId}
            rows={filtered}
            columns={[
              {
                key: 'typeName',
                label: 'Mã đơn / Loại nghỉ',
                render: (r) => (
                  <div>
                    <div style={{ fontWeight: 500 }}>{r.typeName || r.typeCode}</div>
                    <div className="muted-note">{r.requestId}</div>
                  </div>
                ),
              },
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
                key: 'approverName',
                label: 'Người xử lý',
                render: (r) => r.approverName || (r.status === 'PENDING' ? 'Chưa xử lý' : '—'),
              },
              {
                key: 'status',
                label: 'Trạng thái',
                render: (r) => <StatusBadge status={r.status} />,
              },
              {
                key: 'actions',
                label: 'Thao tác',
                render: (r) => (
                  <div className="row-actions">
                    <Button variant="secondary" size="sm" onClick={() => setDetailRow(r)}>
                      Chi tiết
                    </Button>
                    {canRequest && r.status === 'PENDING' && (
                      <Button
                        variant="text"
                        size="sm"
                        loading={cancelingId === r.requestId}
                        onClick={() => handleCancel(r.requestId)}
                      >
                        Hủy đơn
                      </Button>
                    )}
                  </div>
                ),
              },
            ]}
          />

          <p className="muted-note">
            Các đơn đã được xử lý chỉ có thể xem. Bạn không thể tự thay đổi trạng thái đơn đã duyệt hoặc từ chối.
          </p>
        </>
      )}

      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        eyebrow="HRM / LEAVECREATE"
        title="Tạo đơn nghỉ phép"
        subtitle="Đơn được gửi đến người xử lý có quyền phù hợp."
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="leave-create-form" loading={saving}>
              Gửi đơn nghỉ phép
            </Button>
          </>
        }
      >
        <form id="leave-create-form" className="stack-md" onSubmit={handleCreate} noValidate>
          {submitErr && <Banner variant="danger">{submitErr}</Banner>}

          <Select
            label="Loại nghỉ"
            required
            value={form.leaveTypeId}
            onChange={(e) => {
              setForm((p) => ({ ...p, leaveTypeId: e.target.value }));
              setFormErrors((p) => ({ ...p, leaveTypeId: '' }));
            }}
            error={formErrors.leaveTypeId}
          >
            <option value="">Chọn loại nghỉ</option>
            {leaveTypes.map((t) => (
              <option key={t.leaveTypeId} value={t.leaveTypeId}>
                {t.typeName}
              </option>
            ))}
          </Select>

          <div className="form-grid-2">
            <Input
              label="Ngày bắt đầu"
              type="date"
              required
              value={form.startDate}
              onChange={(e) => {
                setForm((p) => ({ ...p, startDate: e.target.value }));
                setFormErrors((p) => ({ ...p, startDate: '', endDate: '' }));
              }}
              error={formErrors.startDate}
            />
            <Input
              label="Ngày kết thúc"
              type="date"
              required
              value={form.endDate}
              onChange={(e) => {
                setForm((p) => ({ ...p, endDate: e.target.value }));
                setFormErrors((p) => ({ ...p, endDate: '' }));
              }}
              error={formErrors.endDate}
            />
            <Select
              label="Buổi bắt đầu"
              value={form.startPeriod}
              onChange={(e) => setForm((p) => ({ ...p, startPeriod: e.target.value }))}
            >
              <option value="FULL_DAY">Cả ngày</option>
              <option value="MORNING">Buổi sáng</option>
              <option value="AFTERNOON">Buổi chiều</option>
            </Select>
            <Select
              label="Buổi kết thúc"
              value={form.endPeriod}
              onChange={(e) => setForm((p) => ({ ...p, endPeriod: e.target.value }))}
            >
              <option value="FULL_DAY">Cả ngày</option>
              <option value="MORNING">Buổi sáng</option>
              <option value="AFTERNOON">Buổi chiều</option>
            </Select>
          </div>

          <Textarea
            label="Lý do"
            required
            placeholder="Trình bày ngắn gọn lý do xin nghỉ..."
            value={form.reason}
            onChange={(e) => {
              setForm((p) => ({ ...p, reason: e.target.value }));
              setFormErrors((p) => ({ ...p, reason: '' }));
            }}
            error={formErrors.reason}
          />

          <Input
            label="Ghi chú"
            placeholder="Thông tin bàn giao công việc (tùy chọn)"
            value={form.note}
            onChange={(e) => setForm((p) => ({ ...p, note: e.target.value }))}
          />

          <p className="muted-note">
            Sau khi gửi, đơn có trạng thái Chờ xử lý. Khi chạy với API thật, hệ thống kiểm tra phân ca và số ngày phép còn lại.
          </p>
        </form>
      </Modal>

      <Modal
        open={Boolean(detailRow)}
        onClose={() => setDetailRow(null)}
        eyebrow="CHI TIẾT ĐƠN NGHỈ"
        title="Chi tiết đơn nghỉ"
        subtitle={detailRow ? `${detailRow.requestId} · ${detailRow.typeName || detailRow.typeCode}` : ''}
        footer={
          <>
            {canRequest && detailRow?.status === 'PENDING' && (
              <Button
                variant="danger"
                loading={cancelingId === detailRow.requestId}
                onClick={() => handleCancel(detailRow.requestId)}
              >
                Hủy đơn này
              </Button>
            )}
            <Button onClick={() => setDetailRow(null)}>Đóng</Button>
          </>
        }
      >
        {detailRow && (
          <div className="stack-md">
            <div>
              <StatusBadge status={detailRow.status} />
            </div>
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Loại nghỉ</span>
                <span className="detail-value">{detailRow.typeName || detailRow.typeCode}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Thời gian</span>
                <span className="detail-value">
                  {formatDate(detailRow.startDate)} – {formatDate(detailRow.endDate)} ({detailRow.totalDays ?? '—'} ngày)
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Lý do</span>
                <span className="detail-value">{detailRow.reason || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Người xử lý</span>
                <span className="detail-value">
                  {detailRow.approverName || (detailRow.status === 'PENDING' ? 'Chưa xử lý' : '—')}
                </span>
              </div>
            </div>
            {(detailRow.decisionComment || detailRow.comments) && (
              <Banner variant={detailRow.status === 'REJECTED' ? 'danger' : 'success'}>
                {detailRow.status === 'REJECTED' ? 'Lý do từ chối: ' : 'Nhận xét: '}
                {detailRow.decisionComment || detailRow.comments}
              </Banner>
            )}
            {detailRow.status === 'APPROVED' && (
              <Banner variant="success">
                Được duyệt lúc {formatDateTime(detailRow.decidedAt || detailRow.updatedAt)}.
              </Banner>
            )}
            {detailRow.status === 'PENDING' && (
              <Banner variant="info">
                Đơn đã được gửi thành công lúc {formatDateTime(detailRow.createdAt)}.
              </Banner>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
}
