import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { policyApi, workLocationApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { formatDate } from '../utils/format';

export function AttendancePoliciesPage() {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('POLICY_WRITE');
  const canReadLocation = hasPermission('LOCATION_READ');

  const [page, setPage] = useState(0);
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [locations, setLocations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({
    policyCode: '',
    policyName: '',
    requireGps: true,
    requireFace: false,
    requireLiveness: false,
    maxGpsAccuracyMeters: '100',
    faceMatchThreshold: '0.8',
    effectiveFrom: new Date().toISOString().slice(0, 10),
    effectiveTo: '',
    status: 'ACTIVE',
    locations: [],
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [saving, setSaving] = useState(false);

  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);
  const [deactivateErr, setDeactivateErr] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [polRes, locRes] = await Promise.all([
        policyApi.list({ page, size: 20 }),
        canReadLocation
          ? ignoreForbidden(workLocationApi.list({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
      ]);
      const content = polRes?.content || [];
      setRows(content);
      setTotalElements(polRes?.totalElements ?? content.length);
      setTotalPages(polRes?.totalPages ?? 1);
      setLocations(locRes?.content || []);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách chính sách chấm công.');
    } finally {
      setLoading(false);
    }
  }, [page, canReadLocation]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const activeLocations = locations.filter((l) => l.status === 'ACTIVE');
  const locMap = Object.fromEntries(locations.map((l) => [l.locationId, l]));

  const openCreate = () => {
    setEditing(null);
    setForm({
      policyCode: '',
      policyName: '',
      requireGps: true,
      requireFace: false,
      requireLiveness: false,
      maxGpsAccuracyMeters: '100',
      faceMatchThreshold: '0.8',
      effectiveFrom: new Date().toISOString().slice(0, 10),
      effectiveTo: '',
      status: 'ACTIVE',
      locations: activeLocations[0]
        ? [{ locationId: activeLocations[0].locationId, allowedRadiusMeters: '200' }]
        : [],
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const openEdit = (pol) => {
    setEditing(pol);
    setForm({
      policyCode: pol.policyCode || '',
      policyName: pol.policyName || '',
      requireGps: Boolean(pol.requireGps),
      requireFace: Boolean(pol.requireFace),
      requireLiveness: Boolean(pol.requireLiveness),
      maxGpsAccuracyMeters: String(pol.maxGpsAccuracyMeters ?? 100),
      faceMatchThreshold: String(pol.faceMatchThreshold ?? 0.8),
      effectiveFrom: pol.effectiveFrom || '',
      effectiveTo: pol.effectiveTo || '',
      status: pol.status || 'ACTIVE',
      locations: (pol.locations || []).map((g) => ({
        locationId: g.locationId,
        allowedRadiusMeters: String(g.allowedRadiusMeters ?? 200),
      })),
    });
    setFormErrors({});
    setSubmitErr('');
    setModalOpen(true);
  };

  const addGeofenceRow = () => {
    const usedIds = new Set(form.locations.map((l) => l.locationId));
    const nextLoc = activeLocations.find((l) => !usedIds.has(l.locationId)) || activeLocations[0];
    setForm((prev) => ({
      ...prev,
      locations: [
        ...prev.locations,
        { locationId: nextLoc?.locationId || '', allowedRadiusMeters: '200' },
      ],
    }));
    setFormErrors((p) => ({ ...p, locations: '' }));
  };

  const updateGeofenceRow = (index, key, val) => {
    setForm((prev) => ({
      ...prev,
      locations: prev.locations.map((row, idx) => (idx === index ? { ...row, [key]: val } : row)),
    }));
    setFormErrors((p) => ({ ...p, locations: '' }));
  };

  const removeGeofenceRow = (index) => {
    setForm((prev) => ({
      ...prev,
      locations: prev.locations.filter((_, idx) => idx !== index),
    }));
  };

  const validate = () => {
    const errs = {};
    if (!form.policyCode.trim()) errs.policyCode = 'Vui lòng nhập mã chính sách.';
    if (!form.policyName.trim()) errs.policyName = 'Vui lòng nhập tên chính sách.';
    if (!form.effectiveFrom) errs.effectiveFrom = 'Vui lòng chọn ngày bắt đầu hiệu lực.';
    if (form.effectiveTo && form.effectiveFrom && form.effectiveTo < form.effectiveFrom) {
      errs.effectiveTo = 'Ngày hết hiệu lực phải sau hoặc bằng ngày bắt đầu.';
    }
    if (form.requireLiveness && !form.requireFace) {
      errs.requireLiveness = 'Bật kiểm tra liveness bắt buộc phải bật xác thực khuôn mặt.';
    }
    const maxAcc = Number(form.maxGpsAccuracyMeters);
    if (!Number.isInteger(maxAcc) || maxAcc <= 0) {
      errs.maxGpsAccuracyMeters = 'Ngưỡng sai số GPS phải là số nguyên dương (> 0).';
    }
    const threshold = Number(form.faceMatchThreshold);
    if (form.faceMatchThreshold === '' || Number.isNaN(threshold) || threshold < 0 || threshold > 1) {
      errs.faceMatchThreshold = 'Ngưỡng khớp khuôn mặt phải nằm trong khoảng 0 đến 1.';
    }
    if (form.status === 'ACTIVE' && form.requireGps && form.locations.length === 0) {
      errs.locations = 'Chính sách bắt buộc GPS ở trạng thái Đang hoạt động cần ít nhất 1 địa điểm geofence.';
    } else {
      const seen = new Set();
      for (const item of form.locations) {
        if (!item.locationId) {
          errs.locations = 'Vui lòng chọn đầy đủ địa điểm geofence.';
          break;
        }
        if (seen.has(item.locationId)) {
          errs.locations = 'Mỗi địa điểm chỉ được chọn một lần trong danh sách geofence.';
          break;
        }
        seen.add(item.locationId);
        const radius = Number(item.allowedRadiusMeters);
        if (!Number.isInteger(radius) || radius <= 0) {
          errs.locations = 'Bán kính geofence phải là số nguyên dương (> 0 mét).';
          break;
        }
      }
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
        policyCode: form.policyCode.trim(),
        policyName: form.policyName.trim(),
        requireGps: Boolean(form.requireGps),
        requireFace: Boolean(form.requireFace),
        requireLiveness: Boolean(form.requireFace && form.requireLiveness),
        maxGpsAccuracyMeters: Number(form.maxGpsAccuracyMeters),
        faceMatchThreshold: Number(form.faceMatchThreshold),
        effectiveFrom: form.effectiveFrom,
        effectiveTo: form.effectiveTo || null,
        status: form.status || 'ACTIVE',
        locations: form.locations.map((l) => ({
          locationId: l.locationId,
          allowedRadiusMeters: Number(l.allowedRadiusMeters),
        })),
      };
      if (editing) {
        await policyApi.update(editing.policyId, payload);
        setBanner(`Đã cập nhật chính sách ${payload.policyName}.`);
      } else {
        await policyApi.create(payload);
        setBanner(`Đã tạo chính sách ${payload.policyName}.`);
      }
      setModalOpen(false);
      loadData();
    } catch (err) {
      setSubmitErr(err.message || 'Không thể lưu chính sách chấm công.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivateErr('');
    setDeactivating(true);
    try {
      await policyApi.delete(deactivateTarget.policyId);
      setBanner(`Đã ngưng hoạt động chính sách ${deactivateTarget.policyName}.`);
      setDeactivateTarget(null);
      loadData();
    } catch (err) {
      setDeactivateErr(err.message || 'Không thể ngưng hoạt động chính sách.');
    } finally {
      setDeactivating(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN TRỊ / CHÍNH SÁCH CHẤM CÔNG</p>
          <h1 className="page-title">Chính sách chấm công</h1>
          <p className="page-subtitle">
            Cấu hình yêu cầu GPS, nhận diện khuôn mặt, liveness và bán kính geofence · {totalElements} chính sách
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            <Button onClick={openCreate}>Thêm chính sách</Button>
          </div>
        )}
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}
      {loading && <LoadingState label="Đang tải danh sách chính sách..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadData} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Chưa có chính sách chấm công"
          description="Tạo chính sách chấm công đầu tiên để áp dụng quy tắc check-in."
          action={canWrite ? <Button onClick={openCreate}>Thêm chính sách</Button> : null}
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.policyId}
          rows={rows}
          pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
          columns={[
            {
              key: 'policyName',
              label: 'Chính sách',
              render: (r) => (
                <div>
                  <div style={{ fontWeight: 500 }}>
                    {r.policyCode} · {r.policyName}
                  </div>
                  <div className="muted-note">
                    {(r.locations || []).length} địa điểm geofence · Sai số GPS ≤ {r.maxGpsAccuracyMeters}m
                  </div>
                </div>
              ),
            },
            {
              key: 'rules',
              label: 'Xác thực yêu cầu',
              render: (r) => (
                <div className="row-actions">
                  <Badge variant={r.requireGps ? 'success' : 'neutral'}>
                    GPS: {r.requireGps ? 'Bật' : 'Tắt'}
                  </Badge>
                  <Badge variant={r.requireFace ? 'warning' : 'neutral'}>
                    Face: {r.requireFace ? `≥ ${r.faceMatchThreshold}` : 'Tắt'}
                  </Badge>
                  <Badge variant={r.requireLiveness ? 'warning' : 'neutral'}>
                    Liveness: {r.requireLiveness ? 'Bật' : 'Tắt'}
                  </Badge>
                </div>
              ),
            },
            {
              key: 'effective',
              label: 'Hiệu lực',
              render: (r) =>
                `${formatDate(r.effectiveFrom)} → ${
                  r.effectiveTo ? formatDate(r.effectiveTo) : 'Không thời hạn'
                }`,
            },
            {
              key: 'status',
              label: 'Trạng thái',
              render: (r) => (
                <StatusBadge
                  status={r.status}
                  labelOverride={r.status === 'ACTIVE' ? 'Đang áp dụng' : 'Tạm ngưng'}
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
        eyebrow={editing ? 'CHỈNH SỬA CHÍNH SÁCH' : 'THÊM CHÍNH SÁCH'}
        title={editing ? 'Cập nhật chính sách chấm công' : 'Thêm chính sách chấm công'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="policy-form" loading={saving}>
              {editing ? 'Lưu thay đổi' : 'Tạo chính sách'}
            </Button>
          </>
        }
      >
        <form id="policy-form" className="stack-md" onSubmit={handleSave} noValidate>
          {submitErr && <Banner variant="danger">{submitErr}</Banner>}
          <div className="form-grid-2">
            <Input
              label="Mã chính sách"
              required
              placeholder="POL_Q1"
              value={form.policyCode}
              onChange={(e) => {
                setForm((p) => ({ ...p, policyCode: e.target.value }));
                setFormErrors((p) => ({ ...p, policyCode: '' }));
              }}
              error={formErrors.policyCode}
            />
            <Input
              label="Tên chính sách"
              required
              placeholder="Chính sách văn phòng chính"
              value={form.policyName}
              onChange={(e) => {
                setForm((p) => ({ ...p, policyName: e.target.value }));
                setFormErrors((p) => ({ ...p, policyName: '' }));
              }}
              error={formErrors.policyName}
            />
            <Input
              label="Hiệu lực từ ngày"
              type="date"
              required
              value={form.effectiveFrom}
              onChange={(e) => {
                setForm((p) => ({ ...p, effectiveFrom: e.target.value }));
                setFormErrors((p) => ({ ...p, effectiveFrom: '' }));
              }}
              error={formErrors.effectiveFrom}
            />
            <Input
              label="Hiệu lực đến ngày"
              type="date"
              value={form.effectiveTo}
              onChange={(e) => {
                setForm((p) => ({ ...p, effectiveTo: e.target.value }));
                setFormErrors((p) => ({ ...p, effectiveTo: '' }));
              }}
              error={formErrors.effectiveTo}
            />
            <Input
              label="Sai số GPS tối đa (mét)"
              type="number"
              min={1}
              required
              value={form.maxGpsAccuracyMeters}
              onChange={(e) => {
                setForm((p) => ({ ...p, maxGpsAccuracyMeters: e.target.value }));
                setFormErrors((p) => ({ ...p, maxGpsAccuracyMeters: '' }));
              }}
              error={formErrors.maxGpsAccuracyMeters}
            />
            <Input
              label="Ngưỡng khớp khuôn mặt (0–1)"
              type="number"
              step="0.05"
              min={0}
              max={1}
              required
              value={form.faceMatchThreshold}
              onChange={(e) => {
                setForm((p) => ({ ...p, faceMatchThreshold: e.target.value }));
                setFormErrors((p) => ({ ...p, faceMatchThreshold: '' }));
              }}
              error={formErrors.faceMatchThreshold}
            />
          </div>

          <div className="row-actions">
            <label style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px' }}>
              <input
                type="checkbox"
                checked={form.requireGps}
                onChange={(e) => setForm((p) => ({ ...p, requireGps: e.target.checked }))}
              />
              <span>Bắt buộc GPS</span>
            </label>
            <label style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px' }}>
              <input
                type="checkbox"
                checked={form.requireFace}
                onChange={(e) =>
                  setForm((p) => ({
                    ...p,
                    requireFace: e.target.checked,
                    requireLiveness: e.target.checked ? p.requireLiveness : false,
                  }))
                }
              />
              <span>Bắt buộc khuôn mặt</span>
            </label>
            <label style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px' }}>
              <input
                type="checkbox"
                checked={form.requireLiveness}
                disabled={!form.requireFace}
                onChange={(e) => setForm((p) => ({ ...p, requireLiveness: e.target.checked }))}
              />
              <span>Kiểm tra liveness</span>
            </label>
          </div>
          {formErrors.requireLiveness && (
            <span className="field-error" role="alert">
              {formErrors.requireLiveness}
            </span>
          )}

          {editing && (
            <Select
              label="Trạng thái"
              value={form.status}
              onChange={(e) => setForm((p) => ({ ...p, status: e.target.value }))}
            >
              <option value="ACTIVE">Đang áp dụng</option>
              <option value="INACTIVE">Tạm ngưng</option>
            </Select>
          )}

          <div className="stack-sm">
            <div className="section-header" style={{ marginBottom: 0 }}>
              <span className="field-label">Địa điểm &amp; bán kính geofence</span>
              <Button variant="secondary" size="sm" onClick={addGeofenceRow} disabled={activeLocations.length === 0}>
                Thêm địa điểm
              </Button>
            </div>
            {form.locations.map((item, idx) => (
              <div key={`${item.locationId}-${idx}`} className="row-actions" style={{ alignItems: 'flex-end' }}>
                <div style={{ flex: 2 }}>
                  <Select
                    label="Địa điểm"
                    value={item.locationId}
                    onChange={(e) => updateGeofenceRow(idx, 'locationId', e.target.value)}
                  >
                    <option value="">Chọn địa điểm...</option>
                    {locations.map((loc) => (
                      <option key={loc.locationId} value={loc.locationId}>
                        {loc.locationCode} · {loc.locationName}
                        {loc.status !== 'ACTIVE' ? ' (Tạm ngưng)' : ''}
                      </option>
                    ))}
                  </Select>
                </div>
                <div style={{ flex: 1 }}>
                  <Input
                    label="Bán kính (m)"
                    type="number"
                    min={1}
                    value={item.allowedRadiusMeters}
                    onChange={(e) => updateGeofenceRow(idx, 'allowedRadiusMeters', e.target.value)}
                  />
                </div>
                <Button variant="text" size="sm" onClick={() => removeGeofenceRow(idx)}>
                  Xóa
                </Button>
              </div>
            ))}
            {form.locations.length === 0 && (
              <p className="muted-note">
                Chưa gắn địa điểm nào. {locMap && activeLocations.length === 0 ? 'Hãy tạo địa điểm ACTIVE trước khi bật geofence.' : ''}
              </p>
            )}
            {formErrors.locations && (
              <span className="field-error" role="alert">
                {formErrors.locations}
              </span>
            )}
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        eyebrow="XÁC NHẬN"
        title="Ngưng hoạt động chính sách?"
        subtitle={
          deactivateTarget
            ? `${deactivateTarget.policyCode} · ${deactivateTarget.policyName}`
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
            Chính sách sau khi ngưng sẽ không còn hiệu lực kiểm tra chấm công mới.
          </p>
        </div>
      </Modal>
    </div>
  );
}
