import { useCallback, useEffect, useState } from 'react';
import { NavLink } from 'react-router-dom';
import { positionApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';

export function PositionsPage() {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('POSITION_WRITE');
  const canReadDept = hasPermission('DEPARTMENT_READ');

  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({ positionCode: '', positionName: '', description: '' });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [saving, setSaving] = useState(false);

  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);

  const loadPositions = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await positionApi.search({
        keyword: keyword.trim() || undefined,
        page,
        size: 20,
      });
      const content = res?.content || [];
      setRows(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách chức vụ.');
    } finally {
      setLoading(false);
    }
  }, [keyword, page]);

  useEffect(() => {
    loadPositions();
  }, [loadPositions]);

  const openCreate = () => {
    setEditing(null);
    setForm({ positionCode: '', positionName: '', description: '' });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const openEdit = (pos) => {
    setEditing(pos);
    setForm({
      positionCode: pos.positionCode || '',
      positionName: pos.positionName || '',
      description: pos.description || '',
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const validate = () => {
    const errs = {};
    if (!form.positionCode.trim()) errs.positionCode = 'Vui lòng nhập mã chức vụ.';
    if (!form.positionName.trim()) errs.positionName = 'Vui lòng nhập tên chức vụ.';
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
        positionCode: form.positionCode.trim(),
        positionName: form.positionName.trim(),
        description: form.description.trim() || null,
      };
      if (editing) {
        await positionApi.update(editing.positionId, payload);
        setBanner(`Đã cập nhật chức vụ ${payload.positionName}.`);
      } else {
        await positionApi.create(payload);
        setBanner(`Đã thêm chức vụ ${payload.positionName}.`);
      }
      setModalOpen(false);
      loadPositions();
    } catch (err) {
      setSubmitErr(err.message || 'Không thể lưu chức vụ.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivating(true);
    try {
      await positionApi.delete(deactivateTarget.positionId);
      setBanner(`Đã ngưng hoạt động chức vụ ${deactivateTarget.positionName}.`);
      setDeactivateTarget(null);
      loadPositions();
    } catch (err) {
      setError(err.message || 'Không thể ngưng hoạt động chức vụ.');
      setDeactivateTarget(null);
    } finally {
      setDeactivating(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="tab-strip" role="tablist" aria-label="Tổ chức">
        {canReadDept && (
          <NavLink
            to="/departments"
            className={({ isActive }) => `tab-link ${isActive ? 'tab-link--active' : ''}`}
          >
            Phòng ban
          </NavLink>
        )}
        <NavLink
          to="/positions"
          className={({ isActive }) => `tab-link ${isActive ? 'tab-link--active' : ''}`}
        >
          Chức vụ
        </NavLink>
      </div>

      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / TỔ CHỨC</p>
          <h1 className="page-title">Chức vụ</h1>
          <p className="page-subtitle">
            Mỗi nhân viên được gán một chức vụ hiện tại · {String(totalElements).padStart(2, '0')} chức vụ
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            <Button onClick={openCreate}>Thêm chức vụ</Button>
          </div>
        )}
      </div>

      {!canWrite && (
        <Banner variant="info">
          Tài khoản hiện tại chỉ có quyền xem danh sách chức vụ (cần quyền POSITION_WRITE để thêm/sửa).
        </Banner>
      )}
      {banner && <Banner variant="success">{banner}</Banner>}

      <div className="card">
        <div className="filter-bar">
          <div className="filter-field filter-field--search">
            <Input
              label="Tìm kiếm chức vụ"
              placeholder="Nhập mã hoặc tên chức vụ..."
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh sách chức vụ..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadPositions} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có chức vụ nào"
          description="Chưa có chức vụ phù hợp với từ khóa tìm kiếm."
          action={canWrite ? <Button onClick={openCreate}>Thêm chức vụ</Button> : null}
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.positionId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'positionName',
              label: 'Chức vụ',
              render: (r) => (
                <span style={{ fontWeight: 500 }}>
                  {r.positionCode} · {r.positionName}
                </span>
              ),
            },
            {
              key: 'description',
              label: 'Mô tả',
              render: (r) => r.description || '—',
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
        eyebrow={editing ? 'HRM / POSITIONEDIT' : 'HRM / POSITIONADD'}
        title={editing ? 'Chỉnh sửa chức vụ' : 'Thêm chức vụ'}
        subtitle="Cập nhật cơ cấu hiện tại của doanh nghiệp."
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="position-form" loading={saving}>
              {editing ? 'Lưu thay đổi' : 'Tạo chức vụ'}
            </Button>
          </>
        }
      >
        <form id="position-form" className="stack-md" onSubmit={handleSave} noValidate>
          {submitErr && <Banner variant="danger">{submitErr}</Banner>}
          <Input
            label="Mã chức vụ"
            required
            placeholder="CV06"
            value={form.positionCode}
            onChange={(e) => {
              setForm((p) => ({ ...p, positionCode: e.target.value }));
              setFormErrors((p) => ({ ...p, positionCode: '' }));
            }}
            error={formErrors.positionCode}
          />
          <Input
            label="Tên chức vụ"
            required
            placeholder="Lập trình viên"
            value={form.positionName}
            onChange={(e) => {
              setForm((p) => ({ ...p, positionName: e.target.value }));
              setFormErrors((p) => ({ ...p, positionName: '' }));
            }}
            error={formErrors.positionName}
          />
          <Textarea
            label="Mô tả"
            placeholder="Mô tả trách nhiệm vị trí..."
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
        title="Ngưng hoạt động chức vụ?"
        subtitle={
          deactivateTarget
            ? `${deactivateTarget.positionCode} · ${deactivateTarget.positionName}`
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
