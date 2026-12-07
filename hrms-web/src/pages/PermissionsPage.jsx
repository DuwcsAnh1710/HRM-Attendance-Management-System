import { useCallback, useEffect, useState } from 'react';
import { accountApi } from '../api/services';
import { Badge } from '../components/ui/Badge';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';

const PERMISSION_MATRIX = [
  { feature: 'Tài khoản & vai trò', admin: 'Quản lý', hr: 'Không', manager: 'Không', employee: 'Không' },
  { feature: 'Nhân viên', admin: 'Quản lý', hr: 'Quản lý', manager: 'Xem nhóm', employee: 'Xem bản thân' },
  { feature: 'Phòng ban / Chức vụ', admin: 'Quản lý', hr: 'Xem', manager: 'Xem', employee: 'Không' },
  { feature: 'Chấm công cá nhân', admin: 'Đầy đủ', hr: 'Xem lịch sử', manager: 'Xem lịch sử', employee: 'Đầy đủ' },
  { feature: 'Chấm công đội nhóm / toàn công ty', admin: 'Xem & duyệt', hr: 'Xem toàn công ty', manager: 'Xem & duyệt nhóm', employee: 'Không' },
  { feature: 'Phê duyệt nghỉ phép', admin: 'Duyệt', hr: 'Xem cá nhân', manager: 'Duyệt nhóm', employee: 'Tạo & xem đơn mình' },
  { feature: 'Dashboard & Báo cáo', admin: 'Toàn công ty', hr: 'Toàn công ty', manager: 'Phạm vi phòng ban', employee: 'Cá nhân' },
];

export function PermissionsPage() {
  const [roles, setRoles] = useState([]);
  const [loading, setLoading] = useState(!USE_MOCK);
  const [error, setError] = useState('');

  const loadRoles = useCallback(async () => {
    if (USE_MOCK) {
      setLoading(false);
      return;
    }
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

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / PHÂN QUYỀN</p>
          <h1 className="page-title">Quyền theo vai trò</h1>
          <p className="page-subtitle">
            Ma trận phân quyền MVP · Admin gán vai trò tại chi tiết tài khoản
          </p>
        </div>
      </div>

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

      {!USE_MOCK && (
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
              ]}
            />
          )}
        </section>
      )}

      <Banner variant="info">
        Quyền thực thi thực tế được kiểm soát bởi backend dựa trên danh sách permission trong JWT trả về từ GET /auth/me.
      </Banner>
    </div>
  );
}
