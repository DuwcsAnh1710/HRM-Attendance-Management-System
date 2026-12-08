import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { authApi, departmentApi, employeeApi, positionApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { formatDate, formatDateTime } from '../utils/format';

export function ProfilePage() {
  const { user, hasPermission } = useAuth();
  const canReadEmp = hasPermission('EMPLOYEE_READ');
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const canReadPos = hasPermission('POSITION_READ');

  const [detail, setDetail] = useState(null);
  const [deptName, setDeptName] = useState('—');
  const [posName, setPosName] = useState('—');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [pwOpen, setPwOpen] = useState(false);
  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [pwError, setPwError] = useState('');
  const [pwSuccess, setPwSuccess] = useState('');
  const [savingPw, setSavingPw] = useState(false);

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const me = await authApi.me();
      let emp = null;
      if (canReadEmp && me?.employeeId) {
        emp = await ignoreForbidden(employeeApi.get(me.employeeId), null);
      }
      const merged = emp ? { ...me, ...emp } : me;
      setDetail(merged);

      if (merged?.departmentName) setDeptName(merged.departmentName);
      if (merged?.positionName) setPosName(merged.positionName);

      const deptId = merged?.departmentId;
      const posId = merged?.positionId;

      if (!merged?.departmentName && deptId && canReadDept) {
        const res = await ignoreForbidden(
          departmentApi.search({ page: 0, size: 100 }),
          null,
        );
        const found = (res?.content || []).find((d) => d.departmentId === deptId);
        if (found) setDeptName(found.departmentName);
      }
      if (!merged?.positionName && posId && canReadPos) {
        const res = await ignoreForbidden(
          positionApi.search({ page: 0, size: 100 }),
          null,
        );
        const found = (res?.content || []).find((p) => p.positionId === posId);
        if (found) setPosName(found.positionName);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải hồ sơ cá nhân.');
    } finally {
      setLoading(false);
    }
  }, [canReadEmp, canReadDept, canReadPos]);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setPwError('');
    if (!oldPassword) {
      setPwError('Vui lòng nhập mật khẩu hiện tại.');
      return;
    }
    if (newPassword.length < 8) {
      setPwError('Mật khẩu mới cần tối thiểu 8 ký tự.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setPwError('Xác nhận mật khẩu mới không khớp.');
      return;
    }
    setSavingPw(true);
    try {
      await authApi.changePassword({ oldPassword, newPassword });
      setPwOpen(false);
      setOldPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPwSuccess('Đã đổi mật khẩu thành công.');
    } catch (err) {
      setPwError(err.message || 'Không thể đổi mật khẩu.');
    } finally {
      setSavingPw(false);
    }
  };

  const info = detail || user;

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">CÁ NHÂN / HỒ SƠ</p>
          <h1 className="page-title">{info?.fullName || 'Hồ sơ cá nhân'}</h1>
          <div className="row-actions">
            <span className="page-subtitle">{info?.employeeCode || '—'}</span>
            {info?.status && <StatusBadge status={info.status} />}
          </div>
        </div>
        <div className="page-actions">
          <Button variant="secondary" onClick={() => setPwOpen(true)}>
            Đổi mật khẩu
          </Button>
        </div>
      </div>

      {pwSuccess && <Banner variant="success">{pwSuccess}</Banner>}
      {loading && <LoadingState label="Đang tải hồ sơ..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadProfile} />}

      {!loading && !error && info && (
        <div className="card stack-lg">
          <div className="detail-grid">
            <div className="detail-item">
              <span className="detail-label">Họ và tên</span>
              <span className="detail-value">{info.fullName || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Ngày sinh / Giới tính</span>
              <span className="detail-value">
                {info.dateOfBirth ? `${formatDate(info.dateOfBirth)} · ${info.gender || '—'}` : info.gender || '—'}
              </span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Email</span>
              <span className="detail-value">{info.email || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Số điện thoại</span>
              <span className="detail-value">{info.phone || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Ngày vào làm</span>
              <span className="detail-value">{formatDate(info.hireDate)}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Phòng ban / Chức vụ</span>
              <span className="detail-value">
                {deptName !== '—' || posName !== '—' ? `${deptName} / ${posName}` : '—'}
              </span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Số CCCD</span>
              <span className="detail-value">{info.cccdNumber || '—'}</span>
            </div>
            <div className="detail-item">
              <span className="detail-label">Vai trò hệ thống</span>
              <div className="row-actions" style={{ marginTop: '4px' }}>
                {(user?.roles || []).map((r) => (
                  <Badge key={r} variant="neutral">{r}</Badge>
                ))}
              </div>
            </div>
          </div>

          <hr className="sidebar-divider" />

          <div className="stack-md">
            <div className="row-actions">
              <h2 className="section-title">Thông tin xác thực CCCD</h2>
              <Badge variant={info.identityVerified ? 'success' : 'neutral'}>
                {info.identityVerified ? 'Đã xác thực' : 'Chưa xác thực'}
              </Badge>
            </div>
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Trạng thái / Phương thức</span>
                <span className="detail-value">
                  {info.identityVerified
                    ? `${info.identityVerificationMethod || 'NFC_CCCD'}${
                        info.identityVerifiedAt ? ` · ${formatDateTime(info.identityVerifiedAt)}` : ''
                      }`
                    : 'Chưa xác thực qua NFC'}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Quốc tịch</span>
                <span className="detail-value">{info.nationality || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Quê quán</span>
                <span className="detail-value">{info.placeOfOrigin || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Nơi thường trú</span>
                <span className="detail-value">{info.permanentAddress || '—'}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Ngày cấp CCCD</span>
                <span className="detail-value">{formatDate(info.cccdIssueDate)}</span>
              </div>
              <div className="detail-item">
                <span className="detail-label">Ngày hết hạn CCCD</span>
                <span className="detail-value">{formatDate(info.cccdExpiryDate)}</span>
              </div>
            </div>
          </div>

          <Banner variant="info">
            Nếu thông tin chưa chính xác, vui lòng liên hệ bộ phận Nhân sự để được cập nhật.
          </Banner>
        </div>
      )}

      <Modal
        open={pwOpen}
        onClose={() => setPwOpen(false)}
        eyebrow="TÀI KHOẢN CÁ NHÂN"
        title="Đổi mật khẩu"
        subtitle="Mật khẩu mới cần tối thiểu 8 ký tự."
        footer={
          <>
            <Button variant="secondary" onClick={() => setPwOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="change-password-form" loading={savingPw}>
              Lưu mật khẩu
            </Button>
          </>
        }
      >
        <form id="change-password-form" className="stack-md" onSubmit={handleChangePassword} noValidate>
          {pwError && <Banner variant="danger">{pwError}</Banner>}
          <Input
            label="Mật khẩu hiện tại"
            type="password"
            required
            value={oldPassword}
            onChange={(e) => setOldPassword(e.target.value)}
            autoComplete="current-password"
          />
          <Input
            label="Mật khẩu mới"
            type="password"
            required
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            autoComplete="new-password"
          />
          <Input
            label="Xác nhận mật khẩu mới"
            type="password"
            required
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            autoComplete="new-password"
          />
        </form>
      </Modal>
    </div>
  );
}
