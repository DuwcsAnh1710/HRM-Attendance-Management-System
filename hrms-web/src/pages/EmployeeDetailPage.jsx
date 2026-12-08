import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ignoreForbidden } from '../api/client';
import { departmentApi, employeeApi, positionApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { formatDate, formatDateTime } from '../utils/format';

export function EmployeeDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('EMPLOYEE_WRITE');
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const canReadPos = hasPermission('POSITION_READ');

  const [emp, setEmp] = useState(null);
  const [deptName, setDeptName] = useState('—');
  const [posName, setPosName] = useState('—');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [statusOpen, setStatusOpen] = useState(false);
  const [newStatus, setNewStatus] = useState('ACTIVE');
  const [saving, setSaving] = useState(false);
  const [statusErr, setStatusErr] = useState('');

  const loadDetail = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [e, depts, poss] = await Promise.all([
        employeeApi.get(id),
        canReadDept
          ? ignoreForbidden(departmentApi.search({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
        canReadPos
          ? ignoreForbidden(positionApi.search({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
      ]);
      setEmp(e);
      setNewStatus(e.status || 'ACTIVE');
      const d = (depts?.content || []).find((x) => x.departmentId === e.departmentId);
      const p = (poss?.content || []).find((x) => x.positionId === e.positionId);
      setDeptName(d?.departmentName || '—');
      setPosName(p?.positionName || '—');
    } catch (err) {
      setError(err.message || 'Không thể tải hồ sơ nhân viên.');
    } finally {
      setLoading(false);
    }
  }, [id, canReadDept, canReadPos]);

  useEffect(() => {
    loadDetail();
  }, [loadDetail]);

  const handleStatusSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    setStatusErr('');
    try {
      const updated = await employeeApi.updateStatus(id, newStatus);
      setEmp(updated);
      setStatusOpen(false);
      setBanner('Đã cập nhật trạng thái làm việc.');
    } catch (err) {
      setStatusErr(err.message || 'Không thể đổi trạng thái làm việc.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">NHÂN VIÊN / {emp?.employeeCode || id}</p>
          <h1 className="page-title">{emp?.fullName || 'Hồ sơ nhân viên'}</h1>
          <div className="row-actions">
            <span className="page-subtitle">
              {posName} · {deptName}
            </span>
            {emp?.status && <StatusBadge status={emp.status} />}
          </div>
        </div>

        <div className="page-actions">
          <Link to="/employees">
            <Button variant="secondary">Quay lại danh sách</Button>
          </Link>
          {canWrite && emp && (
            <>
              <Button variant="secondary" onClick={() => setStatusOpen(true)}>
                Đổi trạng thái
              </Button>
              <Button onClick={() => navigate(`/employees/${id}/edit`)}>
                Chỉnh sửa hồ sơ
              </Button>
            </>
          )}
        </div>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}
      {loading && <LoadingState label="Đang tải hồ sơ nhân viên..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadDetail} />}

      {!loading && !error && emp && (
        <div className="card stack-md">
          <div className="detail-grid">
            <div className="detail-item">
              <span className="detail-label">Mã nhân viên</span>
              <span className="detail-value">{emp.employeeCode || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Email</span>
              <span className="detail-value">{emp.email || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Số điện thoại</span>
              <span className="detail-value">{emp.phone || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Ngày sinh / Giới tính</span>
              <span className="detail-value">
                {emp.dateOfBirth
                  ? `${formatDate(emp.dateOfBirth)} · ${emp.gender || '—'}`
                  : emp.gender || '—'}
              </span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Ngày vào làm</span>
              <span className="detail-value">{formatDate(emp.hireDate)}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Ngày nghỉ việc</span>
              <span className="detail-value">{formatDate(emp.terminationDate)}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Phòng ban / Chức vụ</span>
              <span className="detail-value">
                {deptName} / {posName}
              </span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Số CCCD</span>
              <span className="detail-value">{emp.cccdNumber || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Địa chỉ</span>
              <span className="detail-value">{emp.address || '—'}</span>
            </div>
          </div>

          <hr className="sidebar-divider" />

          <div className="stack-md">
            <div className="row-actions">
              <h2 className="section-title">Thông tin xác thực CCCD</h2>
              <Badge variant={emp.identityVerified ? 'success' : 'neutral'}>
                {emp.identityVerified ? 'Đã xác thực' : 'Chưa xác thực'}
              </Badge>
            </div>
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Trạng thái / Phương thức</span>
                <span className="detail-value">
                  {emp.identityVerified
                    ? `${emp.identityVerificationMethod || 'NFC_CCCD'}${
                        emp.identityVerifiedAt ? ` · ${formatDateTime(emp.identityVerifiedAt)}` : ''
                      }`
                    : 'Chưa xác thực qua NFC'}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Quốc tịch</span>
                <span className="detail-value">{emp.nationality || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Quê quán</span>
                <span className="detail-value">{emp.placeOfOrigin || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Nơi thường trú</span>
                <span className="detail-value">{emp.permanentAddress || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Ngày cấp CCCD</span>
                <span className="detail-value">{formatDate(emp.cccdIssueDate)}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Ngày hết hạn CCCD</span>
                <span className="detail-value">{formatDate(emp.cccdExpiryDate)}</span>
              </div>
            </div>
          </div>
        </div>
      )}

      <Modal
        open={statusOpen}
        onClose={() => setStatusOpen(false)}
        eyebrow="CẬP NHẬT TRẠNG THÁI"
        title="Đổi trạng thái làm việc"
        subtitle={emp ? `${emp.fullName} · ${emp.employeeCode}` : ''}
        footer={
          <>
            <Button variant="secondary" onClick={() => setStatusOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="detail-status-form" loading={saving}>
              Xác nhận
            </Button>
          </>
        }
      >
        <form id="detail-status-form" className="stack-md" onSubmit={handleStatusSave}>
          {statusErr && <Banner variant="danger">{statusErr}</Banner>}
          <Select
            label="Trạng thái mới"
            required
            value={newStatus}
            onChange={(e) => setNewStatus(e.target.value)}
          >
            <option value="ACTIVE">Đang làm việc</option>
            <option value="ON_LEAVE">Đang nghỉ phép</option>
            <option value="INACTIVE">Tạm ngưng</option>
            <option value="TERMINATED">Đã nghỉ việc</option>
          </Select>
          <p className="muted-note">
            Lịch sử chấm công và nghỉ phép được giữ nguyên khi thay đổi trạng thái làm việc.
          </p>
        </form>
      </Modal>
    </div>
  );
}
