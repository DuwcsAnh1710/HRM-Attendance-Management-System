import { useCallback, useEffect, useState } from 'react';
import { workLocationApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';

export function WorkLocationsPage() {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('LOCATION_WRITE');

  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({
    locationCode: '',
    locationName: '',
    address: '',
    latitude: '10.775844',
    longitude: '106.701823',
    status: 'ACTIVE',
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [saving, setSaving] = useState(false);

  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);
  const [deactivateErr, setDeactivateErr] = useState('');

  const loadLocations = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await workLocationApi.list({ page, size: 20 });
      const content = res?.content || [];
      setRows(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách địa điểm làm việc.');
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    loadLocations();
  }, [loadLocations]);

  const openCreate = () => {
    setEditing(null);
    setForm({
      locationCode: '',
      locationName: '',
      address: '',
      latitude: '10.775844',
      longitude: '106.701823',
      status: 'ACTIVE',
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const openEdit = (loc) => {
    setEditing(loc);
    setForm({
      locationCode: loc.locationCode || '',
      locationName: loc.locationName || '',
      address: loc.address || '',
      latitude: loc.latitude !== null && loc.latitude !== undefined ? String(loc.latitude) : '',
      longitude: loc.longitude !== null && loc.longitude !== undefined ? String(loc.longitude) : '',
      status: loc.status || 'ACTIVE',
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const validate = () => {
    const errs = {};
    if (!form.locationCode.trim()) errs.locationCode = 'Vui lòng nhập mã địa điểm.';
    if (!form.locationName.trim()) errs.locationName = 'Vui lòng nhập tên địa điểm.';
    const lat = Number(form.latitude);
    if (form.latitude === '' || Number.isNaN(lat) || lat < -90 || lat > 90) {
      errs.latitude = 'Vĩ độ phải là số trong khoảng -90 đến 90.';
    }
    const lon = Number(form.longitude);
    if (form.longitude === '' || Number.isNaN(lon) || lon < -180 || lon > 180) {
      errs.longitude = 'Kinh độ phải là số trong khoảng -180 đến 180.';
    }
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
        locationCode: form.locationCode.trim(),
        locationName: form.locationName.trim(),
        address: form.address.trim() || null,
        latitude: Number(form.latitude),
        longitude: Number(form.longitude),
        status: form.status || 'ACTIVE',
      };
      if (editing) {
        await workLocationApi.update(editing.locationId, payload);
        setBanner(`Đã cập nhật địa điểm ${payload.locationName}.`);
      } else {
        await workLocationApi.create(payload);
        setBanner(`Đã thêm địa điểm ${payload.locationName}.`);
      }
      setModalOpen(false);
      loadLocations();
    } catch (err) {
      setSubmitErr(err.message || 'Không thể lưu địa điểm làm việc.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivateErr('');
    setDeactivating(true);
    try {
      await workLocationApi.delete(deactivateTarget.locationId);
      setBanner(`Đã ngưng hoạt động địa điểm ${deactivateTarget.locationName}.`);
      setDeactivateTarget(null);
      loadLocations();
    } catch (err) {
      setDeactivateErr(err.message || 'Không thể ngưng hoạt động địa điểm này.');
    } finally {
      setDeactivating(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / ĐỊA ĐIỂM CHẤM CÔNG</p>
          <h1 className="page-title">Địa điểm làm việc (Geofence)</h1>
          <p className="page-subtitle">
            Quản lý tọa độ văn phòng hợp lệ dùng cho kiểm tra vị trí GPS · {totalElements} địa điểm
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            <Button onClick={openCreate}>Thêm địa điểm</Button>
          </div>
        )}
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}
      {loading && <LoadingState label="Đang tải danh sách địa điểm..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadLocations} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có địa điểm làm việc"
          description="Thêm tọa độ văn phòng để gắn vào chính sách chấm công GPS."
          action={canWrite ? <Button onClick={openCreate}>Thêm địa điểm</Button> : null}
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.locationId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'locationName',
              label: 'Địa điểm',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>
                    {r.locationCode} · {r.locationName}
                  </div>
                  <div className="muted-note">{r.address || '—'}</div>
                </div>
              ),
            },
            {
              key: 'coords',
              label: 'Tọa độ (Lat, Lng)',
              render: (r) => `${r.latitude}, ${r.longitude}`,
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
            ...(canWrite
              ? [
                  {
                    key: 'actions',
                    label: 'Thao tác',
                    render: (r) => (
                      <div className="row-actions">
                        <Button variant="secondary" size="sm" onClick={() => openEdit(r)}>
                          Chỉnh sửa
                        </Button>
                        {r.status === 'ACTIVE' && (
                          <Button
                            variant="text"
                            size="sm"
                            onClick={() => {
                              setDeactivateErr('');
                              setDeactivateTarget(r);
                            }}
                          >
                            Ngưng
                          </Button>
                        )}
                      </div>
                    ),
                  },
                ]
              : []),
          ]}
        />
      )}

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        eyebrow={editing ? 'CHỈNH SỬA ĐỊA ĐIỂM' : 'THÊM ĐỊA ĐIỂM'}
        title={editing ? 'Cập nhật địa điểm làm việc' : 'Thêm địa điểm làm việc'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="location-form" loading={saving}>
              {editing ? 'Lưu thay đổi' : 'Tạo địa điểm'}
            </Button>
          </>
        }
      >
        <form id="location-form" className="stack-md" onSubmit={handleSave} noValidate>
          {submitErr && <Banner variant="danger">{submitErr}</Banner>}
          <div className="form-grid-2">
            <Input
              label="Mã địa điểm"
              required
              placeholder="LOC_CN1"
              value={form.locationCode}
              onChange={(e) => {
                setForm((p) => ({ ...p, locationCode: e.target.value }));
                setFormErrors((p) => ({ ...p, locationCode: '' }));
              }}
              error={formErrors.locationCode}
            />
            <Input
              label="Tên địa điểm"
              required
              placeholder="Văn phòng Quận 1"
              value={form.locationName}
              onChange={(e) => {
                setForm((p) => ({ ...p, locationName: e.target.value }));
                setFormErrors((p) => ({ ...p, locationName: '' }));
              }}
              error={formErrors.locationName}
            />
            <Input
              label="Vĩ độ (Latitude)"
              type="number"
              step="0.000001"
              required
              value={form.latitude}
              onChange={(e) => {
                setForm((p) => ({ ...p, latitude: e.target.value }));
                setFormErrors((p) => ({ ...p, latitude: '' }));
              }}
              error={formErrors.latitude}
            />
            <Input
              label="Kinh độ (Longitude)"
              type="number"
              step="0.000001"
              required
              value={form.longitude}
              onChange={(e) => {
                setForm((p) => ({ ...p, longitude: e.target.value }));
                setFormErrors((p) => ({ ...p, longitude: '' }));
              }}
              error={formErrors.longitude}
            />
          </div>
          <Textarea
            label="Địa chỉ"
            placeholder="Số nhà, đường, quận/huyện..."
            value={form.address}
            onChange={(e) => setForm((p) => ({ ...p, address: e.target.value }))}
          />
          {editing && (
            <Select
              label="Trạng thái"
              value={form.status}
              onChange={(e) => setForm((p) => ({ ...p, status: e.target.value }))}
            >
              <option value="ACTIVE">Đang hoạt động</option>
              <option value="INACTIVE">Tạm ngưng</option>
            </Select>
          )}
        </form>
      </Modal>

      <Modal
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        eyebrow="XÁC NHẬN"
        title="Ngưng hoạt động địa điểm?"
        subtitle={
          deactivateTarget
            ? `${deactivateTarget.locationCode} · ${deactivateTarget.locationName}`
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
        <div className="stack-md">
          {deactivateErr && <Banner variant="danger">{deactivateErr}</Banner>}
          <p className="muted-note">
            Địa điểm đang gắn trong chính sách chấm công hiệu lực sẽ bị chặn ngưng cho đến khi gỡ khỏi chính sách.
          </p>
        </div>
      </Modal>
    </div>
  );
}
