import { useCallback, useEffect, useState } from 'react';
import { accountApi, employeeApi } from '../api/services';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';

function getPrimaryRoleCode(row) {
  if (!row) return 'EMPLOYEE';
  const roles = Array.isArray(row.roles) ? row.roles : [];
  if (roles.includes('ADMIN')) return 'ADMIN';
  if (roles.includes('HR')) return 'HR';
  if (roles.includes('MANAGER')) return 'MANAGER';
  return row.roleCode || roles[0] || 'EMPLOYEE';
}

export function AccountsPage() {
  const [keyword, setKeyword] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [selected, setSelected] = useState(null);
  const [modalMode, setModalMode] = useState('detail'); // 'detail' | 'role' | 'disable' | 'result'
  const [newRole, setNewRole] = useState('EMPLOYEE');
  const [newScope, setNewScope] = useState('Cá nhân');
  const [modalErr, setModalErr] = useState('');
  const [saving, setSaving] = useState(false);

  const loadAccounts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (USE_MOCK) {
        const list = await accountApi.listMock({
          keyword,
          roleCode: roleFilter,
          accountStatus: statusFilter,
        });
        setRows(list);
        setTotalElements(list.length);
        setTotalPages(1);
      } else {
        const res = await accountApi.list({
          keyword: keyword.trim() || undefined,
          roleCode: roleFilter || undefined,
          status: statusFilter || undefined,
          page,
          size: 50,
        });
        const content = res?.content || [];
        setRows(content);
        setTotalElements(res?.totalElements ?? content.length);
        setTotalPages(res?.totalPages ?? 1);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách tài khoản.');
    } finally {
      setLoading(false);
    }
  }, [keyword, roleFilter, statusFilter, page]);

  useEffect(() => {
    loadAccounts();
  }, [loadAccounts]);

  const openDetail = (acc) => {
    setSelected(acc);
    setNewRole(getPrimaryRoleCode(acc));
    setNewScope(acc.manageScope || 'Cá nhân');
    setModalErr('');
    setModalMode('detail');
  };

  const handleSaveRole = async (e) => {
    e.preventDefault();
    if (!selected) return;
    setModalErr('');
    setSaving(true);
    try {
      if (USE_MOCK) {
        await accountApi.updateRoleMock(selected.employeeId, {
          roleCode: newRole,
          manageScope: newScope,
        });
      } else {
        const nextRoles = newRole === 'EMPLOYEE' ? ['EMPLOYEE'] : [newRole, 'EMPLOYEE'];
        await accountApi.updateRoles(selected.employeeId, nextRoles);
      }
      setModalMode('result');
      setBanner(`Đã cập nhật vai trò cho ${selected.email}.`);
      loadAccounts();
    } catch (err) {
      setModalErr(err.message || 'Không thể cập nhật vai trò.');
    } finally {
      setSaving(false);
    }
  };

  const handleToggleAccountStatus = async () => {
    if (!selected) return;
    setModalErr('');
    setSaving(true);
    try {
      if (USE_MOCK) {
        const next = selected.accountStatus === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
        await accountApi.updateStatusMock(selected.employeeId, next);
      } else {
        const next = selected.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
        await employeeApi.updateStatus(selected.employeeId, next);
      }
      setModalMode('result');
      setBanner(`Đã cập nhật trạng thái tài khoản ${selected.email}.`);
      loadAccounts();
    } catch (err) {
      setModalErr(err.message || 'Không thể thay đổi trạng thái tài khoản.');
    } finally {
      setSaving(false);
    }
  };

  const isAccActive = (row) => {
    if (!row) return false;
    return USE_MOCK ? row.accountStatus === 'ACTIVE' : row.status === 'ACTIVE';
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / TÀI KHOẢN</p>
          <h1 className="page-title">Tài khoản &amp; quyền truy cập</h1>
          <p className="page-subtitle">
            Quản trị tài khoản đăng nhập hệ thống · {totalElements} tài khoản
          </p>
        </div>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}

      <div className="card">
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          <div className="filter-field filter-field--search">
            <Input
              label="Tìm kiếm tài khoản"
              placeholder="Nhập email, tên hoặc mã nhân viên..."
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>
          <div className="filter-field">
            <Select
              label="Vai trò"
              value={roleFilter}
              onChange={(e) => {
                setRoleFilter(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Tất cả vai trò</option>
              <option value="ADMIN">Admin</option>
              <option value="HR">HR</option>
              <option value="MANAGER">Manager</option>
              <option value="EMPLOYEE">Employee</option>
            </Select>
          </div>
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
              <option value="INACTIVE">Vô hiệu hóa</option>
            </Select>
          </div>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh sách tài khoản..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadAccounts} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Không có tài khoản phù hợp"
          description="Thử thay đổi từ khóa tìm kiếm hoặc bộ lọc trạng thái."
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.employeeId}
          rows={rows}
          pagination={USE_MOCK ? null : { page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'email',
              label: 'Tài khoản / Nhân viên',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>{r.email}</div>
                  <div className="muted-note">
                    {r.fullName} · {r.employeeCode}
                    {r.departmentName ? ` · ${r.departmentName}` : ''}
                  </div>
                </div>
              ),
            },
            {
              key: 'role',
              label: 'Vai trò',
              render: (r) =>
                USE_MOCK ? (
                  <Badge variant="neutral">{r.roleCode}</Badge>
                ) : (
                  <div className="row-actions">
                    {(r.roles || []).map((role) => (
                      <Badge key={role} variant={role === 'ADMIN' ? 'success' : 'neutral'}>
                        {role}
                      </Badge>
                    ))}
                  </div>
                ),
            },
            {
              key: 'status',
              label: 'Trạng thái',
              render: (r) => (
                <StatusBadge
                  status={isAccActive(r) ? 'ACTIVE' : 'INACTIVE'}
                  labelOverride={isAccActive(r) ? 'Đang hoạt động' : 'Vô hiệu hóa'}
                />
              ),
            },
            {
              key: 'actions',
              label: 'Thao tác',
              render: (r) => (
                <Button variant="secondary" size="sm" onClick={() => openDetail(r)}>
                  Quản lý
                </Button>
              ),
            },
          ]}
        />
      )}

      <Modal
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
        eyebrow="HRM / ACCOUNTDETAIL"
        title={
          modalMode === 'role'
            ? 'Xác nhận thay đổi vai trò'
            : modalMode === 'disable'
              ? isAccActive(selected)
                ? 'Vô hiệu hóa tài khoản?'
                : 'Kích hoạt lại tài khoản?'
              : modalMode === 'result'
                ? 'Đã cập nhật tài khoản'
                : 'Quản lý tài khoản'
        }
        subtitle={
          selected ? `${selected.email} · ${selected.fullName} · ${selected.employeeCode}` : ''
        }
        footer={
          selected ? (
            modalMode === 'detail' ? (
              <>
                <Button variant="secondary" onClick={() => setSelected(null)}>
                  Đóng
                </Button>
                <Button
                  variant={isAccActive(selected) ? 'danger' : 'primary'}
                  onClick={() => {
                    setModalErr('');
                    setModalMode('disable');
                  }}
                >
                  {isAccActive(selected) ? 'Vô hiệu hóa' : 'Kích hoạt lại'}
                </Button>
                <Button
                  onClick={() => {
                    setModalErr('');
                    setModalMode('role');
                  }}
                >
                  Đổi vai trò
                </Button>
              </>
            ) : modalMode === 'role' ? (
              <>
                <Button variant="secondary" onClick={() => setModalMode('detail')}>
                  Quay lại
                </Button>
                <Button type="submit" form="role-change-form" loading={saving}>
                  Xác nhận thay đổi
                </Button>
              </>
            ) : modalMode === 'disable' ? (
              <>
                <Button variant="secondary" onClick={() => setModalMode('detail')}>
                  Hủy
                </Button>
                <Button
                  variant={isAccActive(selected) ? 'danger' : 'primary'}
                  loading={saving}
                  onClick={handleToggleAccountStatus}
                >
                  Xác nhận
                </Button>
              </>
            ) : (
              <Button onClick={() => setSelected(null)}>Đóng</Button>
            )
          ) : null
        }
      >
        {selected && modalMode === 'detail' && (
          <div className="stack-md">
            <StatusBadge
              status={isAccActive(selected) ? 'ACTIVE' : 'INACTIVE'}
              labelOverride={isAccActive(selected) ? 'Đang hoạt động' : 'Vô hiệu hóa'}
            />
            <div className="detail-grid">
              <div className="detail-item">
                <span className="detail-label">Vai trò hiện tại</span>
                <span className="detail-value">
                  {USE_MOCK ? selected.roleCode : (selected.roles || []).join(', ') || '—'}
                </span>
              </div>
              <div className="detail-item">
                <span className="detail-label">
                  {USE_MOCK ? 'Phạm vi quản lý' : 'Phòng ban / Chức vụ'}
                </span>
                <span className="detail-value">
                  {USE_MOCK
                    ? selected.manageScope
                    : `${selected.departmentName || '—'} / ${selected.positionName || '—'}`}
                </span>
              </div>
            </div>
            <p className="muted-note">
              Thay đổi vai trò hoặc vô hiệu hóa tài khoản ảnh hưởng đến quyền đăng nhập và dữ liệu được truy cập.
            </p>
          </div>
        )}

        {selected && modalMode === 'role' && (
          <form id="role-change-form" className="stack-md" onSubmit={handleSaveRole}>
            {modalErr && <Banner variant="danger">{modalErr}</Banner>}
            <Select
              label="Vai trò mới"
              required
              value={newRole}
              onChange={(e) => setNewRole(e.target.value)}
            >
              <option value="ADMIN">Admin</option>
              <option value="HR">HR</option>
              <option value="MANAGER">Manager</option>
              <option value="EMPLOYEE">Employee</option>
            </Select>
            {USE_MOCK ? (
              <Input
                label="Phạm vi quản lý"
                required
                value={newScope}
                onChange={(e) => setNewScope(e.target.value)}
              />
            ) : (
              <Banner variant="info">
                Khi gán ADMIN, HR hoặc MANAGER, hệ thống giữ kèm vai trò EMPLOYEE để tài khoản vẫn thực hiện được chấm công và nghỉ phép cá nhân.
              </Banner>
            )}
          </form>
        )}

        {selected && modalMode === 'disable' && (
          <div className="stack-md">
            {modalErr && <Banner variant="danger">{modalErr}</Banner>}
            <Banner variant={isAccActive(selected) ? 'warning' : 'info'}>
              {isAccActive(selected)
                ? 'Người dùng sẽ không thể đăng nhập hoặc chấm công. Hồ sơ và lịch sử vẫn được giữ nguyên.'
                : 'Tài khoản sẽ được kích hoạt trở lại để đăng nhập hệ thống.'}
            </Banner>
          </div>
        )}

        {modalMode === 'result' && (
          <Banner variant="success">Thay đổi tài khoản đã được lưu thành công.</Banner>
        )}
      </Modal>
    </div>
  );
}
