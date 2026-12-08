import { useCallback, useEffect, useMemo, useState } from 'react';
import { accountApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Modal } from '../components/ui/Modal';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';

const PERMISSION_MATRIX = [
  { feature: 'Tài khoản & vai trò', admin: 'Quản lý', hr: 'Xem (không gán role)', manager: 'Không', employee: 'Không' },
  { feature: 'Nhân viên', admin: 'Quản lý', hr: 'Quản lý', manager: 'Xem nhóm', employee: 'Xem bản thân' },
  { feature: 'Phòng ban / Chức vụ', admin: 'Quản lý', hr: 'Quản lý', manager: 'Xem', employee: 'Không' },
  { feature: 'Ca làm việc & Phân ca', admin: 'Quản lý', hr: 'Xem', manager: 'Xem', employee: 'Xem lịch mình' },
  { feature: 'Chấm công cá nhân', admin: 'Đầy đủ', hr: 'Xem lịch sử', manager: 'Xem lịch sử', employee: 'Đầy đủ' },
  { feature: 'Chấm công & Điều chỉnh', admin: 'Xem & duyệt', hr: 'Xem & duyệt', manager: 'Xem & duyệt nhóm', employee: 'Tạo điều chỉnh' },
  { feature: 'Phê duyệt nghỉ phép', admin: 'Duyệt', hr: 'Duyệt', manager: 'Duyệt nhóm', employee: 'Tạo & xem đơn mình' },
  { feature: 'Sinh trắc học', admin: 'Xem & thu hồi', hr: 'Xem & thu hồi', manager: 'Không', employee: 'Tự đăng ký' },
  { feature: 'Dashboard & Báo cáo CSV', admin: 'Toàn công ty', hr: 'Toàn công ty', manager: 'Phạm vi phòng ban', employee: 'Cá nhân' },
];

const KNOWN_PERMISSION_CODES = [
  'DEPARTMENT_READ', 'DEPARTMENT_WRITE',
  'POSITION_READ', 'POSITION_WRITE',
  'EMPLOYEE_READ', 'EMPLOYEE_WRITE',
  'SHIFT_READ', 'SHIFT_WRITE',
  'LOCATION_READ', 'LOCATION_WRITE',
  'POLICY_READ', 'POLICY_WRITE',
  'DEVICE_READ', 'DEVICE_WRITE',
  'BIOMETRIC_READ', 'BIOMETRIC_WRITE',
  'ATTENDANCE_READ', 'ATTENDANCE_CHECKIN', 'ATTENDANCE_ADJUST', 'ATTENDANCE_ADJUST_APPROVE',
  'LEAVE_READ', 'LEAVE_REQUEST', 'LEAVE_APPROVE', 'LEAVE_BALANCE_MANAGE',
  'REPORT_VIEW', 'RBAC_MANAGE',
];

export function PermissionsPage() {
  const { hasPermission } = useAuth();
  const canManageRbac = hasPermission('RBAC_MANAGE');

  const [roles, setRoles] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [editingRole, setEditingRole] = useState(null);
  const [selectedCodes, setSelectedCodes] = useState([]);
  const [saveErr, setSaveErr] = useState('');
  const [saving, setSaving] = useState(false);

  const loadRoles = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await accountApi.roles();
      setRoles(Array.isArray(list) ? list : []);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách vai trò & quyền.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadRoles();
  }, [loadRoles]);

  const allPermissionCodes = useMemo(() => {
    const set = new Set(KNOWN_PERMISSION_CODES);
    roles.forEach((r) => (r.permissions || []).forEach((p) => set.add(p)));
    return Array.from(set).sort();
  }, [roles]);

  const openEditPermissions = (role) => {
    setEditingRole(role);
    setSelectedCodes([...(role.permissions || [])]);
    setSaveErr('');
  };

  const togglePermission = (code) => {
    if (editingRole?.roleCode === 'ADMIN' && code === 'RBAC_MANAGE') {
      return;
    }
    setSelectedCodes((prev) =>
      prev.includes(code) ? prev.filter((item) => item !== code) : [...prev, code],
    );
  };

  const handleSavePermissions = async (e) => {
    e.preventDefault();
    if (!editingRole) return;
    setSaveErr('');
    setSaving(true);
    try {
      const payloadCodes =
        editingRole.roleCode === 'ADMIN' && !selectedCodes.includes('RBAC_MANAGE')
          ? [...selectedCodes, 'RBAC_MANAGE']
          : selectedCodes;
      await accountApi.updateRolePermissions(editingRole.roleId, payloadCodes);
      setBanner(`Đã cập nhật ${payloadCodes.length} quyền cho vai trò ${editingRole.roleCode}.`);
      setEditingRole(null);
      loadRoles();
    } catch (err) {
      setSaveErr(err.message || 'Không thể cập nhật quyền cho vai trò.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / PHÂN QUYỀN</p>
          <h1 className="page-title">Quyền theo vai trò</h1>
          <p className="page-subtitle">
            Ma trận phân quyền MVP &amp; cấu hình chi tiết quyền thực thi trên hệ thống
          </p>
        </div>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}

      <Table
        rowKey={(r) => r.feature}
        rows={PERMISSION_MATRIX}
        columns={[
          {
            key: 'feature',
            label: 'Chức năng',
            render: (r) => <span style={{ fontWeight: 500 }}>{r.feature}</span>,
          },
          {
            key: 'admin',
            label: 'Admin',
            render: (r) => <Badge variant="success">{r.admin}</Badge>,
          },
          {
            key: 'hr',
            label: 'HR',
            render: (r) => <Badge variant="neutral">{r.hr}</Badge>,
          },
          {
            key: 'manager',
            label: 'Manager',
            render: (r) => <Badge variant="neutral">{r.manager}</Badge>,
          },
          {
            key: 'employee',
            label: 'Employee',
            render: (r) => <Badge variant="neutral">{r.employee}</Badge>,
          },
        ]}
      />

      <section className="stack-md">
        <h2 className="section-title">Danh sách quyền thực tế từ hệ thống</h2>
        {loading && <LoadingState label="Đang tải danh sách quyền RBAC..." />}
        {!loading && error && <ErrorState message={error} onRetry={loadRoles} />}
        {!loading && !error && (
          <Table
            rowKey={(r) => r.roleId}
            rows={roles}
            columns={[
              {
                key: 'roleCode',
                label: 'Vai trò',
                render: (r) => (
                  <div>
                    <div style={{ fontWeight: 500 }}>{r.roleCode}</div>
                    <div className="muted-note">{r.roleName}</div>
                  </div>
                ),
              },
              {
                key: 'count',
                label: 'Số quyền',
                render: (r) => <Badge variant="neutral">{(r.permissions || []).length}</Badge>,
              },
              {
                key: 'permissions',
                label: 'Mã quyền (RBAC)',
                render: (r) => (
                  <span className="muted-note">
                    {(r.permissions || []).join(', ') || '—'}
                  </span>
                ),
              },
              ...(canManageRbac
                ? [
                    {
                      key: 'actions',
                      label: 'Thao tác',
                      render: (r) => (
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={() => openEditPermissions(r)}
                        >
                          Chỉnh sửa quyền
                        </Button>
                      ),
                    },
                  ]
                : []),
            ]}
          />
        )}
      </section>

      <Banner variant="info">
        Quyền thực thi thực tế được kiểm soát bởi backend dựa trên danh sách permission trong JWT trả về từ GET /auth/me (Admin cần đăng nhập lại hoặc làm mới phiên nếu thay đổi quyền của chính mình).
      </Banner>

      <Modal
        open={Boolean(editingRole)}
        onClose={() => setEditingRole(null)}
        eyebrow="RBAC / CẤU HÌNH QUYỀN"
        title={`Chỉnh sửa quyền vai trò ${editingRole?.roleCode || ''}`}
        subtitle={`${editingRole?.roleName || ''} · Đã chọn ${selectedCodes.length} quyền`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setEditingRole(null)}>
              Hủy
            </Button>
            <Button type="submit" form="role-permissions-form" loading={saving}>
              Lưu danh sách quyền
            </Button>
          </>
        }
      >
        <form id="role-permissions-form" className="stack-md" onSubmit={handleSavePermissions}>
          {saveErr && <Banner variant="danger">{saveErr}</Banner>}
          {editingRole?.roleCode === 'ADMIN' && (
            <Banner variant="info">
              Vai trò ADMIN bắt buộc phải giữ quyền <code>RBAC_MANAGE</code> để tránh mất quyền quản trị.
            </Banner>
          )}
          <div className="form-grid-2">
            {allPermissionCodes.map((code) => {
              const checked = selectedCodes.includes(code);
              const locked = editingRole?.roleCode === 'ADMIN' && code === 'RBAC_MANAGE';
              return (
                <label
                  key={code}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 'var(--space-2)',
                    padding: 'var(--space-2)',
                    border: '1px solid var(--line)',
                    borderRadius: 'var(--radius-md)',
                    cursor: locked ? 'not-allowed' : 'pointer',
                    opacity: locked ? 0.75 : 1,
                    fontSize: '13px',
                  }}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={locked}
                    onChange={() => togglePermission(code)}
                  />
                  <span>{code}</span>
                </label>
              );
            })}
          </div>
        </form>
      </Modal>
    </div>
  );
}
