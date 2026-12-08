import { useCallback, useEffect, useState } from 'react';
import { NavLink } from 'react-router-dom';
import { ignoreForbidden } from '../api/client';
import { departmentApi, employeeApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';

export function DepartmentsPage() {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('DEPARTMENT_WRITE');
  const canReadPos = hasPermission('POSITION_READ');
  const canReadEmp = hasPermission('EMPLOYEE_READ');

  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [empCounts, setEmpCounts] = useState({});
  const [employees, setEmployees] = useState([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({
    departmentCode: '',
    departmentName: '',
    description: '',
    managerId: '',
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [saving, setSaving] = useState(false);

  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);

  const loadDepartments = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [deptRes, empRes] = await Promise.all([
        departmentApi.search({ keyword: keyword.trim() || undefined, page, size: 20 }),
        canReadEmp
          ? ignoreForbidden(employeeApi.search({ page: 0, size: 200 }), null)
          : Promise.resolve(null),
      ]);
      const content = deptRes?.content || [];
      setRows(content);
      setTotalElements(deptRes?.totalElements ?? content.length);
      setTotalPages(deptRes?.totalPages ?? 1);

      if (empRes?.content) {
        setEmployees(empRes.content);
        const counts = {};
        for (const e of empRes.content) {
          if (e.departmentId && e.status === 'ACTIVE') {
            counts[e.departmentId] = (counts[e.departmentId] || 0) + 1;
          }
        }
        setEmpCounts(counts);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách phòng ban.');
    } finally {
      setLoading(false);
    }
  }, [keyword, page, canReadEmp]);

  useEffect(() => {
    loadDepartments();
  }, [loadDepartments]);

  const openCreate = () => {
    setEditing(null);
    setForm({ departmentCode: '', departmentName: '', description: '', managerId: '' });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const openEdit = (dept) => {
    setEditing(dept);
    setForm({
      departmentCode: dept.departmentCode || '',
      departmentName: dept.departmentName || '',
      description: dept.description || '',
      managerId: dept.managerId || '',
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const validate = () => {
    const errs = {};
    if (!form.departmentCode.trim()) errs.departmentCode = 'Vui lòng nhập mã phòng ban.';
    if (!form.departmentName.trim()) errs.departmentName = 'Vui lòng nhập tên phòng ban.';
    setFormErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSubmitErr('');
    if (!validate()) return;
    setSaving(true);
    try {
      const payload = {
        departmentCode: form.departmentCode.trim(),
        departmentName: form.departmentName.trim(),
        description: form.description.trim() || null,
        managerId: form.managerId || null,
      };
      if (editing) {
        await departmentApi.update(editing.departmentId, payload);
        setBanner(`Đã cập nhật phòng ban ${payload.departmentName}.`);
      } else {
        await departmentApi.create(payload);
        setBanner(`Đã thêm phòng ban ${payload.departmentName}.`);
      }
      setModalOpen(false);
      loadDepartments();
    } catch (err) {
      setSubmitErr(err.message || 'Không thể lưu phòng ban.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivating(true);
    try {
      await departmentApi.delete(deactivateTarget.departmentId);
      setBanner(`Đã ngưng hoạt động phòng ban ${deactivateTarget.departmentName}.`);
      setDeactivateTarget(null);
      loadDepartments();
    } catch (err) {
      setBanner('');
      setError(err.message || 'Không thể ngưng hoạt động phòng ban.');
      setDeactivateTarget(null);
    } finally {
      setDeactivating(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="tab-strip" role="tablist" aria-label="Tổ chức">
        <NavLink
          to="/departments"
          className={({ isActive }) => `tab-link ${isActive ? 'tab-link--active' : ''}`}
        >
          Phòng ban
        </NavLink>
        {canReadPos && (
          <NavLink
            to="/positions"
            className={({ isActive }) => `tab-link ${isActive ? 'tab-link--active' : ''}`}
          >
            Chức vụ
          </NavLink>
        )}
      </div>

      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / TỔ CHỨC</p>
          <h1 className="page-title">Phòng ban</h1>
          <p className="page-subtitle">
            Cơ cấu hiện tại và phân bổ nhân sự · {String(totalElements).padStart(2, '0')} phòng ban
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            <Button onClick={openCreate}>Thêm phòng ban</Button>
          </div>
        )}
      </div>

      {!canWrite && (
        <Banner variant="info">
          Tài khoản hiện tại chỉ có quyền xem danh sách phòng ban (cần quyền DEPARTMENT_WRITE để thêm/sửa).
        </Banner>
      )}
      {banner && <Banner variant="success">{banner}</Banner>}

      <div className="card">
        <div className="filter-bar">
          <div className="filter-field filter-field--search">
            <Input
              label="Tìm kiếm phòng ban"
              placeholder="Nhập mã hoặc tên phòng ban..."
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh sách phòng ban..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadDepartments} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có phòng ban nào"
          description="Chưa có phòng ban phù hợp với từ khóa tìm kiếm."
          action={canWrite ? <Button onClick={openCreate}>Thêm phòng ban</Button> : null}
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.departmentId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'departmentName',
              label: 'Phòng ban',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>
                    {r.departmentCode} · {r.departmentName}
                  </div>
                  {r.description && <div className="muted-note">{r.description}</div>}
                </div>
              ),
            },
            {
              key: 'managerName',
              label: 'Manager phụ trách',
              render: (r) => r.managerName || '—',
            },
            {
              key: 'headcount',
              label: 'Nhân viên',
              render: (r) =>
                typeof r.activeEmployeeCount === 'number'
                  ? String(r.activeEmployeeCount).padStart(2, '0')
                  : canReadEmp
                    ? String(empCounts[r.departmentId] || 0).padStart(2, '0')
                    : '—',
            },
            {
              key: 'status',
              label: 'Trạng thái',
              render: (r) => (
                <StatusBadge
                  status={r.status}
                  labelOverride={r.status === 'ACTIVE' ? 'Đang hoạt động' : 'Tạm ngưng'}
                />
              ),
            },
            {
              key: 'actions',
              label: 'Thao tác',
              render: (r) =>
                canWrite ? (
                  <div className="row-actions">
                    <Button variant="secondary" size="sm" onClick={() => openEdit(r)}>
                      Chỉnh sửa
                    </Button>
                    {r.status === 'ACTIVE' && (
                      <Button
                        variant="text"
                        size="sm"
                        onClick={() => setDeactivateTarget(r)}
                      >
                        Ngưng
                      </Button>
                    )}
                  </div>
                ) : (
                  '—'
                ),
            },
          ]}
        />
      )}

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        eyebrow={editing ? 'HRM / DEPARTMENTEDIT' : 'HRM / DEPARTMENTADD'}
        title={editing ? 'Chỉnh sửa phòng ban' : 'Thêm phòng ban'}
        subtitle="Cập nhật cơ cấu hiện tại của doanh nghiệp."
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="department-form" loading={saving}>
              {editing ? 'Lưu thay đổi' : 'Tạo phòng ban'}
            </Button>
          </>
        }
      >
        <form id="department-form" className="stack-md" onSubmit={handleSave} noValidate>
          {submitErr && <Banner variant="danger">{submitErr}</Banner>}
          <Input
            label="Mã phòng ban"
            required
            placeholder="PB06"
            value={form.departmentCode}
            onChange={(e) => {
              setForm((p) => ({ ...p, departmentCode: e.target.value }));
              setFormErrors((p) => ({ ...p, departmentCode: '' }));
            }}
            error={formErrors.departmentCode}
          />
          <Input
            label="Tên phòng ban"
            required
            placeholder="Kỹ thuật"
            value={form.departmentName}
            onChange={(e) => {
              setForm((p) => ({ ...p, departmentName: e.target.value }));
              setFormErrors((p) => ({ ...p, departmentName: '' }));
            }}
            error={formErrors.departmentName}
          />
          <Select
            label="Manager phụ trách"
            value={form.managerId}
            onChange={(e) => setForm((p) => ({ ...p, managerId: e.target.value }))}
          >
            <option value="">Chưa gán quản lý</option>
            {employees
              .filter((emp) => emp.status === 'ACTIVE' || emp.employeeId === form.managerId)
              .map((emp) => (
                <option key={emp.employeeId} value={emp.employeeId}>
                  {emp.employeeCode} · {emp.fullName}
                </option>
              ))}
          </Select>
          <Textarea
            label="Mô tả"
            placeholder="Chức năng, nhiệm vụ chính của phòng ban..."
            value={form.description}
            onChange={(e) => setForm((p) => ({ ...p, description: e.target.value }))}
          />
          {editing && (
            <p className="muted-note">
              Tạm ngưng không xóa hồ sơ nhân viên hoặc dữ liệu lịch sử liên quan.
            </p>
          )}
        </form>
      </Modal>

      <Modal
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        eyebrow="XÁC NHẬN"
        title="Ngưng hoạt động phòng ban?"
        subtitle={
          deactivateTarget
            ? `${deactivateTarget.departmentCode} · ${deactivateTarget.departmentName}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setDeactivateTarget(null)}>
              Hủy
            </Button>
            <Button variant="danger" loading={deactivating} onClick={handleDeactivate}>
              Ngưng hoạt động
            </Button>
          </>
        }
      >
        <p className="muted-note">
          Tạm ngưng không xóa hồ sơ nhân viên hoặc dữ liệu lịch sử liên quan.
        </p>
      </Modal>
    </div>
  );
}
