import { useCallback, useEffect, useState } from 'react';
import { biometricAdminApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { formatDateTime } from '../utils/format';

export function BiometricsPage() {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('BIOMETRIC_WRITE');

  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [detailTarget, setDetailTarget] = useState(null);
  const [detailData, setDetailData] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');

  const [actionModal, setActionModal] = useState(null); // { mode: 'REVOKE'|'PURGE', row }
  const [reason, setReason] = useState('');
  const [acting, setActing] = useState(false);
  const [actionErr, setActionErr] = useState('');

  const loadList = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await biometricAdminApi.list({ page, size: 20 });
      const content = res?.content || [];
      setRows(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách hồ sơ sinh trắc học.');
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    loadList();
  }, [loadList]);

  const openDetail = async (row) => {
    setDetailTarget(row);
    setDetailData(null);
    setDetailError('');
    setDetailLoading(true);
    try {
      const res = await biometricAdminApi.get(row.employeeId);
      setDetailData(res);
    } catch (err) {
      setDetailError(err.message || 'Không thể tải lịch sử hồ sơ khuôn mặt.');
    } finally {
      setDetailLoading(false);
    }
  };

  const handleConfirmAction = async (e) => {
    e.preventDefault();
    if (!actionModal) return;
    const { mode, row } = actionModal;
    setActionErr('');
    setActing(true);
    try {
      if (mode === 'REVOKE') {
        const res = await biometricAdminApi.revoke(row.employeeId, reason.trim());
        setBanner(
          `Đã thu hồi ${res?.affectedProfiles ?? 1} hồ sơ khuôn mặt đang hoạt động của ${row.employeeName}.`,
        );
      } else {
        const res = await biometricAdminApi.purge(row.employeeId);
        setBanner(
          `Đã xóa dữ liệu sinh trắc học (${res?.affectedProfiles ?? 0} hồ sơ) của ${row.employeeName}.`,
        );
      }
      setActionModal(null);
      setReason('');
      loadList();
    } catch (err) {
      setActionErr(err.message || 'Không thể thực hiện thao tác sinh trắc học.');
    } finally {
      setActing(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / SINH TRẮC HỌC</p>
          <h1 className="page-title">Quản lý sinh trắc học</h1>
          <p className="page-subtitle">
            Theo dõi đồng thuận, lịch sử hồ sơ khuôn mặt và thu hồi/xóa dữ liệu sinh trắc · {totalElements} nhân viên
          </p>
        </div>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}
      {loading && <LoadingState label="Đang tải danh sách sinh trắc học..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadList} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có dữ liệu sinh trắc học"
          description="Chưa có nhân viên nào đăng ký đồng thuận hoặc hồ sơ khuôn mặt."
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.employeeId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'employee',
              label: 'Nhân viên',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>{r.employeeName}</div>
                  <div className="muted-note">{r.employeeCode}</div>
                </div>
              ),
            },
            {
              key: 'consent',
              label: 'Đồng thuận (Consent)',
              render: (r) => (
                <div>
                  <StatusBadge status={r.consentStatus || 'NONE'} />
                  {r.consentRecordedAt && (
                    <div className="muted-note">{formatDateTime(r.consentRecordedAt)}</div>
                  )}
                </div>
              ),
            },
            {
              key: 'profile',
              label: 'Hồ sơ khuôn mặt hiện tại',
              render: (r) =>
                r.profile ? (
                  <div>
                    <StatusBadge status={r.profile.status} />
                    <div className="muted-note">
                      Model: {r.profile.modelVersion || '—'} · Đăng ký: {formatDateTime(r.profile.enrolledAt)}
                    </div>
                  </div>
                ) : (
                  <StatusBadge status="NONE" />
                ),
            },
            {
              key: 'actions',
              label: 'Thao tác',
              render: (r) => (
                <div className="row-actions">
                  <Button variant="secondary" size="sm" onClick={() => openDetail(r)}>
                    Lịch sử
                  </Button>
                  {canWrite && r.profile?.status === 'ACTIVE' && (
                    <Button
                      variant="text"
                      size="sm"
                      onClick={() => {
                        setActionErr('');
                        setReason('');
                        setActionModal({ mode: 'REVOKE', row: r });
                      }}
                    >
                      Thu hồi
                    </Button>
                  )}
                  {canWrite && r.profile && (
                    <Button
                      variant="danger"
                      size="sm"
                      onClick={() => {
                        setActionErr('');
                        setActionModal({ mode: 'PURGE', row: r });
                      }}
                    >
                      Xóa dữ liệu
                    </Button>
                  )}
                </div>
              ),
            },
          ]}
        />
      )}

      <Modal
        open={Boolean(detailTarget)}
        onClose={() => setDetailTarget(null)}
        eyebrow="HỒ SƠ KHUÔN MẶT"
        title={`Lịch sử sinh trắc học · ${detailTarget?.employeeName || ''}`}
        subtitle={detailTarget?.employeeCode || ''}
        footer={<Button onClick={() => setDetailTarget(null)}>Đóng</Button>}
      >
        {detailLoading && <LoadingState label="Đang tải lịch sử hồ sơ..." />}
        {!detailLoading && detailError && (
          <ErrorState message={detailError} onRetry={() => openDetail(detailTarget)} />
        )}
        {!detailLoading && !detailError && detailData && (
          <div className="stack-md">
            {(detailData.profiles || []).length === 0 ? (
              <EmptyState
                title="Chưa có lịch sử profile"
                description="Nhân viên này hiện không có bản ghi hồ sơ khuôn mặt nào."
              />
            ) : (
              <Table
                rowKey={(p) => p.profileId}
                rows={detailData.profiles}
                columns={[
                  {
                    key: 'status',
                    label: 'Trạng thái',
                    render: (p) => <StatusBadge status={p.status} />,
                  },
                  { key: 'modelVersion', label: 'Model' },
                  {
                    key: 'enrolledAt',
                    label: 'Đăng ký',
                    render: (p) => formatDateTime(p.enrolledAt),
                  },
                  {
                    key: 'revokedAt',
                    label: 'Thu hồi',
                    render: (p) => formatDateTime(p.revokedAt),
                  },
                ]}
              />
            )}
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(actionModal)}
        onClose={() => setActionModal(null)}
        eyebrow="XÁC NHẬN SINH TRẮC HỌC"
        title={
          actionModal?.mode === 'REVOKE'
            ? 'Thu hồi hồ sơ khuôn mặt?'
            : 'Xóa vĩnh viễn dữ liệu sinh trắc học?'
        }
        subtitle={
          actionModal?.row
            ? `${actionModal.row.employeeCode} · ${actionModal.row.employeeName}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setActionModal(null)}>
              Hủy
            </Button>
            <Button type="submit" form="bio-action-form" variant="danger" loading={acting}>
              {actionModal?.mode === 'REVOKE' ? 'Xác nhận thu hồi' : 'Xác nhận xóa (Purge)'}
            </Button>
          </>
        }
      >
        <form id="bio-action-form" className="stack-md" onSubmit={handleConfirmAction}>
          {actionErr && <Banner variant="danger">{actionErr}</Banner>}
          {actionModal?.mode === 'REVOKE' ? (
            <>
              <Textarea
                label="Lý do thu hồi"
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="Ví dụ: Yêu cầu đăng ký lại khuôn mặt mới..."
              />
              <p className="muted-note">
                Sau khi thu hồi, nhân viên cần đăng ký lại khuôn mặt nếu chính sách yêu cầu.
              </p>
            </>
          ) : (
            <Banner variant="warning">
              Hành động Purge chỉ thực hiện được sau khi hồ sơ đã được Thu hồi (không còn ACTIVE). Dữ liệu embedding sẽ bị xóa khỏi hồ sơ.
            </Banner>
          )}
        </form>
      </Modal>
    </div>
  );
}
