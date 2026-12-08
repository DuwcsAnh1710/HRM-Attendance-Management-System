import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { deviceApi, employeeApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { formatDateTime } from '../utils/format';

export function DevicesPage() {
  const { hasRole, hasPermission } = useAuth();
  const isOrgManager = hasRole('ADMIN') || hasRole('HR');
  const canReadEmp = hasPermission('EMPLOYEE_READ');
  const canWrite = hasPermission('DEVICE_WRITE');

  const [employeeId, setEmployeeId] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [employees, setEmployees] = useState([]);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [confirmAction, setConfirmAction] = useState(null); // { mode: 'LOCK'|'UNLOCK'|'REVOKE', device }
  const [acting, setActing] = useState(false);
  const [actionErr, setActionErr] = useState('');

  useEffect(() => {
    if (!isOrgManager || !canReadEmp) return;
    ignoreForbidden(employeeApi.search({ page: 0, size: 200 }), { content: [] }).then((res) => {
      setEmployees(res?.content || []);
    });
  }, [isOrgManager, canReadEmp]);

  const loadDevices = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await deviceApi.list({
        employeeId: isOrgManager && employeeId ? employeeId : undefined,
        status: statusFilter || undefined,
        page,
        size: 20,
      });
      const content = res?.content || [];
      setRows(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách thiết bị đăng ký.');
    } finally {
      setLoading(false);
    }
  }, [isOrgManager, employeeId, statusFilter, page]);

  useEffect(() => {
    loadDevices();
  }, [loadDevices]);

  const handleConfirm = async () => {
    if (!confirmAction) return;
    const { mode, device } = confirmAction;
    setActionErr('');
    setActing(true);
    try {
      if (mode === 'REVOKE') {
        await deviceApi.revoke(device.deviceId);
        setBanner(`Đã thu hồi vĩnh viễn thiết bị ${device.deviceName || device.deviceId}.`);
      } else {
        const nextStatus = mode === 'LOCK' ? 'LOCKED' : 'ACTIVE';
        await deviceApi.updateStatus(device.deviceId, nextStatus);
        setBanner(
          `Đã ${mode === 'LOCK' ? 'khóa' : 'mở khóa'} thiết bị ${device.deviceName || device.deviceId}.`,
        );
      }
      setConfirmAction(null);
      loadDevices();
    } catch (err) {
      setActionErr(err.message || 'Không thể cập nhật trạng thái thiết bị.');
    } finally {
      setActing(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / THIẾT BỊ ĐĂNG KÝ</p>
          <h1 className="page-title">Thiết bị đăng ký</h1>
          <p className="page-subtitle">
            {isOrgManager
              ? `Theo dõi, khóa/mở khóa hoặc thu hồi thiết bị đăng ký chấm công · ${totalElements} thiết bị`
              : `Danh sách thiết bị đã đăng ký của bạn · ${totalElements} thiết bị`}
          </p>
        </div>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}

      <div className="card">
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          {isOrgManager && canReadEmp && (
            <div className="filter-field filter-field--search">
              <Select
                label="Nhân viên"
                value={employeeId}
                onChange={(e) => {
                  setEmployeeId(e.target.value);
                  setPage(0);
                }}
              >
                <option value="">Tất cả nhân viên</option>
                {employees.map((emp) => (
                  <option key={emp.employeeId} value={emp.employeeId}>
                    {emp.employeeCode} · {emp.fullName}
                  </option>
                ))}
              </Select>
            </div>
          )}
          <div className="filter-field">
            <Select
              label="Trạng thái"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Tất cả</option>
              <option value="ACTIVE">Đang hoạt động</option>
              <option value="LOCKED">Đã khóa</option>
              <option value="REVOKED">Đã thu hồi</option>
            </Select>
          </div>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh sách thiết bị..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadDevices} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có thiết bị phù hợp"
          description="Chưa ghi nhận thiết bị nào khớp điều kiện lọc hiện tại."
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.deviceId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'device',
              label: 'Thiết bị / Nhân viên',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>
                    {r.deviceName || r.deviceType || 'Thiết bị không tên'}
                  </div>
                  <div className="muted-note">
                    {r.employeeName || '—'} {r.employeeCode ? `(${r.employeeCode})` : ''}
                  </div>
                </div>
              ),
            },
            {
              key: 'platform',
              label: 'Loại / Hệ điều hành',
              render: (r) =>
                `${r.deviceType || '—'} · ${r.operatingSystem || '—'}${
                  r.browserName ? ` (${r.browserName})` : ''
                }`,
            },
            {
              key: 'registeredAt',
              label: 'Đăng ký / Dùng gần nhất',
              render: (r) => (
                <div>
                  <div>{formatDateTime(r.registeredAt)}</div>
                  <div className="muted-note">Gần nhất: {formatDateTime(r.lastUsedAt)}</div>
                </div>
              ),
            },
            {
              key: 'status',
              label: 'Trạng thái',
              render: (r) => (
                <StatusBadge
                  status={r.status}
                  labelOverride={
                    r.status === 'ACTIVE'
                      ? 'Đang hoạt động'
                      : r.status === 'LOCKED'
                        ? 'Đã khóa'
                        : 'Đã thu hồi'
                  }
                />
              ),
            },
            ...(canWrite
              ? [
                  {
                    key: 'actions',
                    label: 'Thao tác',
                    render: (r) =>
                      r.status === 'REVOKED' ? (
                        <span className="muted-note">Đã thu hồi</span>
                      ) : (
                        <div className="row-actions">
                          {isOrgManager && (
                            <Button
                              variant="secondary"
                              size="sm"
                              onClick={() => {
                                setActionErr('');
                                setConfirmAction({
                                  mode: r.status === 'ACTIVE' ? 'LOCK' : 'UNLOCK',
                                  device: r,
                                });
                              }}
                            >
                              {r.status === 'ACTIVE' ? 'Khóa' : 'Mở khóa'}
                            </Button>
                          )}
                          <Button
                            variant="text"
                            size="sm"
                            onClick={() => {
                              setActionErr('');
                              setConfirmAction({ mode: 'REVOKE', device: r });
                            }}
                          >
                            Thu hồi
                          </Button>
                        </div>
                      ),
                  },
                ]
              : []),
          ]}
        />
      )}

      <Modal
        open={Boolean(confirmAction)}
        onClose={() => setConfirmAction(null)}
        eyebrow="XÁC NHẬN THIẾT BỊ"
        title={
          confirmAction?.mode === 'REVOKE'
            ? 'Thu hồi vĩnh viễn thiết bị?'
            : confirmAction?.mode === 'LOCK'
              ? 'Khóa thiết bị này?'
              : 'Mở khóa thiết bị này?'
        }
        subtitle={
          confirmAction?.device
            ? `${confirmAction.device.deviceName || confirmAction.device.deviceType} · ${confirmAction.device.employeeName || ''}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmAction(null)}>
              Hủy
            </Button>
            <Button
              variant={confirmAction?.mode === 'UNLOCK' ? 'primary' : 'danger'}
              loading={acting}
              onClick={handleConfirm}
            >
              {confirmAction?.mode === 'REVOKE'
                ? 'Xác nhận thu hồi'
                : confirmAction?.mode === 'LOCK'
                  ? 'Khóa thiết bị'
                  : 'Mở khóa'}
            </Button>
          </>
        }
      >
        <div className="stack-md">
          {actionErr && <Banner variant="danger">{actionErr}</Banner>}
          <p className="muted-note">
            {confirmAction?.mode === 'REVOKE'
              ? 'Thiết bị đã thu hồi không thể kích hoạt lại; nhân viên sẽ phải đăng ký thiết bị mới.'
              : confirmAction?.mode === 'LOCK'
                ? 'Thiết bị bị khóa sẽ tạm thời không sử dụng được cho tới khi Admin/HR mở khóa.'
                : 'Thiết bị sẽ hoạt động trở lại bình thường.'}
          </p>
        </div>
      </Modal>
    </div>
  );
}
