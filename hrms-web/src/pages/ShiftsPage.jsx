import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { employeeApi, shiftApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Badge, StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { formatDate } from '../utils/format';

const WEEKDAYS = [
  { day: 1, label: 'T2' },
  { day: 2, label: 'T3' },
  { day: 3, label: 'T4' },
  { day: 4, label: 'T5' },
  { day: 5, label: 'T6' },
  { day: 6, label: 'T7' },
  { day: 7, label: 'CN' },
];

function normalizeTimeInput(val) {
  if (!val) return '';
  return val.length === 5 ? `${val}:00` : val;
}

function shortTime(val) {
  if (!val) return '—';
  return String(val).slice(0, 5);
}

export function ShiftsPage({ initialTab = 'shifts' }) {
  const { hasPermission } = useAuth();
  const canWrite = hasPermission('SHIFT_WRITE');
  const canReadEmp = hasPermission('EMPLOYEE_READ');

  const [tab, setTab] = useState(initialTab); // 'shifts' | 'assignments'

  useEffect(() => {
    setTab(initialTab);
  }, [initialTab]);

  // Tab 1: Shifts
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [shifts, setShifts] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [shiftModalOpen, setShiftModalOpen] = useState(false);
  const [editingShift, setEditingShift] = useState(null);
  const [shiftForm, setShiftForm] = useState({
    shiftCode: '',
    shiftName: '',
    startTime: '08:00',
    endTime: '17:00',
    breakMinutes: '60',
    lateGraceMinutes: '10',
    earlyLeaveGraceMinutes: '10',
    isOvernight: false,
  });
  const [shiftErrors, setShiftErrors] = useState({});
  const [shiftSubmitErr, setShiftSubmitErr] = useState('');
  const [savingShift, setSavingShift] = useState(false);

  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);
  const [deactivateErr, setDeactivateErr] = useState('');

  // Tab 2: Shift assignments
  const [employees, setEmployees] = useState([]);
  const [selectedEmpId, setSelectedEmpId] = useState('');
  const [assignments, setAssignments] = useState([]);
  const [assignLoading, setAssignLoading] = useState(false);
  const [assignError, setAssignError] = useState('');
  const [assignModalOpen, setAssignModalOpen] = useState(false);
  const [allActiveShifts, setAllActiveShifts] = useState([]);
  const [assignForm, setAssignForm] = useState({
    shiftId: '',
    effectiveFrom: '',
    effectiveTo: '',
    daysOfWeek: [1, 2, 3, 4, 5],
  });
  const [assignFormErrors, setAssignFormErrors] = useState({});
  const [assignSubmitErr, setAssignSubmitErr] = useState('');
  const [savingAssign, setSavingAssign] = useState(false);
  const [unassignTarget, setUnassignTarget] = useState(null);
  const [unassigning, setUnassigning] = useState(false);

  const loadShifts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await shiftApi.search({
        keyword: keyword.trim() || undefined,
        page,
        size: 20,
      });
      const content = res?.content || [];
      setShifts(content);
      setTotalElements(res?.totalElements ?? content.length);
      setTotalPages(res?.totalPages ?? 1);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách ca làm việc.');
    } finally {
      setLoading(false);
    }
  }, [keyword, page]);

  useEffect(() => {
    loadShifts();
  }, [loadShifts]);

  useEffect(() => {
    if (tab !== 'assignments') return;
    let active = true;
    Promise.all([
      canReadEmp
        ? ignoreForbidden(employeeApi.search({ page: 0, size: 200 }), { content: [] })
        : Promise.resolve({ content: [] }),
      shiftApi.search({ page: 0, size: 100 }).catch(() => ({ content: [] })),
    ]).then(([empRes, shRes]) => {
      if (!active) return;
      const empList = empRes?.content || [];
      setEmployees(empList);
      if (!selectedEmpId && empList.length > 0) {
        setSelectedEmpId(empList[0].employeeId);
      }
      setAllActiveShifts((shRes?.content || []).filter((s) => s.status === 'ACTIVE'));
    });
    return () => {
      active = false;
    };
  }, [tab, canReadEmp, selectedEmpId]);

  const loadAssignments = useCallback(async () => {
    if (tab !== 'assignments' || !selectedEmpId) return;
    setAssignLoading(true);
    setAssignError('');
    try {
      const list = await shiftApi.assignments(selectedEmpId);
      setAssignments(Array.isArray(list) ? list : []);
    } catch (err) {
      setAssignError(err.message || 'Không thể tải danh sách phân ca.');
    } finally {
      setAssignLoading(false);
    }
  }, [tab, selectedEmpId]);

  useEffect(() => {
    loadAssignments();
  }, [loadAssignments]);

  const openCreateShift = () => {
    setEditingShift(null);
    setShiftForm({
      shiftCode: '',
      shiftName: '',
      startTime: '08:00',
      endTime: '17:00',
      breakMinutes: '60',
      lateGraceMinutes: '10',
      earlyLeaveGraceMinutes: '10',
      isOvernight: false,
    });
    setShiftErrors({});
    setShiftSubmitErr('');
    setShiftModalOpen(true);
  };

  const openEditShift = (sh) => {
    setEditingShift(sh);
    setShiftForm({
      shiftCode: sh.shiftCode || '',
      shiftName: sh.shiftName || '',
      startTime: shortTime(sh.startTime),
      endTime: shortTime(sh.endTime),
      breakMinutes: String(sh.breakMinutes ?? 0),
      lateGraceMinutes: String(sh.lateGraceMinutes ?? 0),
      earlyLeaveGraceMinutes: String(sh.earlyLeaveGraceMinutes ?? 0),
      isOvernight: Boolean(sh.isOvernight),
    });
    setShiftErrors({});
    setShiftSubmitErr('');
    setShiftModalOpen(true);
  };

  const validateShift = () => {
    const errs = {};
    if (!shiftForm.shiftCode.trim()) errs.shiftCode = 'Vui lòng nhập mã ca.';
    if (!shiftForm.shiftName.trim()) errs.shiftName = 'Vui lòng nhập tên ca.';
    if (!shiftForm.startTime) errs.startTime = 'Vui lòng chọn giờ bắt đầu.';
    if (!shiftForm.endTime) errs.endTime = 'Vui lòng chọn giờ kết thúc.';
    if (shiftForm.startTime && shiftForm.endTime) {
      const crossesMidnight = shiftForm.endTime <= shiftForm.startTime;
      if (crossesMidnight && !shiftForm.isOvernight) {
        errs.endTime = 'Giờ kết thúc trước giờ bắt đầu yêu cầu đánh dấu ca qua đêm.';
      }
      if (!crossesMidnight && shiftForm.isOvernight) {
        errs.isOvernight = 'Ca qua đêm yêu cầu giờ kết thúc nhỏ hơn hoặc bằng giờ bắt đầu.';
      }
    }
    if (Number(shiftForm.breakMinutes) < 0 || Number.isNaN(Number(shiftForm.breakMinutes))) {
      errs.breakMinutes = 'Phút nghỉ phải lớn hơn hoặc bằng 0.';
    }
    if (Number(shiftForm.lateGraceMinutes) < 0 || Number.isNaN(Number(shiftForm.lateGraceMinutes))) {
      errs.lateGraceMinutes = 'Ân hạn đi muộn phải lớn hơn hoặc bằng 0.';
    }
    if (
      Number(shiftForm.earlyLeaveGraceMinutes) < 0 ||
      Number.isNaN(Number(shiftForm.earlyLeaveGraceMinutes))
    ) {
      errs.earlyLeaveGraceMinutes = 'Ân hạn về sớm phải lớn hơn hoặc bằng 0.';
    }
    setShiftErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSaveShift = async (e) => {
    e.preventDefault();
    setShiftSubmitErr('');
    if (!validateShift()) return;
    setSavingShift(true);
    try {
      const payload = {
        shiftCode: shiftForm.shiftCode.trim(),
        shiftName: shiftForm.shiftName.trim(),
        startTime: normalizeTimeInput(shiftForm.startTime),
        endTime: normalizeTimeInput(shiftForm.endTime),
        breakMinutes: Number(shiftForm.breakMinutes),
        lateGraceMinutes: Number(shiftForm.lateGraceMinutes),
        earlyLeaveGraceMinutes: Number(shiftForm.earlyLeaveGraceMinutes),
        isOvernight: Boolean(shiftForm.isOvernight),
      };
      if (editingShift) {
        await shiftApi.update(editingShift.shiftId, payload);
        setBanner(`Đã cập nhật ca làm việc ${payload.shiftName}.`);
      } else {
        await shiftApi.create(payload);
        setBanner(`Đã tạo ca làm việc ${payload.shiftName}.`);
      }
      setShiftModalOpen(false);
      loadShifts();
    } catch (err) {
      setShiftSubmitErr(err.message || 'Không thể lưu ca làm việc.');
    } finally {
      setSavingShift(false);
    }
  };

  const handleDeactivateShift = async () => {
    if (!deactivateTarget) return;
    setDeactivateErr('');
    setDeactivating(true);
    try {
      await shiftApi.delete(deactivateTarget.shiftId);
      setBanner(`Đã ngưng hoạt động ca ${deactivateTarget.shiftName}.`);
      setDeactivateTarget(null);
      loadShifts();
    } catch (err) {
      setDeactivateErr(err.message || 'Không thể ngưng hoạt động ca làm việc.');
    } finally {
      setDeactivating(false);
    }
  };

  const openAssignModal = () => {
    setAssignForm({
      shiftId: allActiveShifts[0]?.shiftId || '',
      effectiveFrom: new Date().toISOString().slice(0, 10),
      effectiveTo: '',
      daysOfWeek: [1, 2, 3, 4, 5],
    });
    setAssignFormErrors({});
    setAssignSubmitErr('');
    setAssignModalOpen(true);
  };

  const toggleDay = (day) => {
    setAssignForm((prev) => {
      const next = prev.daysOfWeek.includes(day)
        ? prev.daysOfWeek.filter((d) => d !== day)
        : [...prev.daysOfWeek, day].sort();
      return { ...prev, daysOfWeek: next };
    });
    setAssignFormErrors((p) => ({ ...p, daysOfWeek: '' }));
  };

  const handleCreateAssignment = async (e) => {
    e.preventDefault();
    const errs = {};
    if (!selectedEmpId) errs.employeeId = 'Vui lòng chọn nhân viên.';
    if (!assignForm.shiftId) errs.shiftId = 'Vui lòng chọn ca làm việc.';
    if (!assignForm.effectiveFrom) errs.effectiveFrom = 'Vui lòng chọn ngày bắt đầu hiệu lực.';
    if (
      assignForm.effectiveTo &&
      assignForm.effectiveFrom &&
      assignForm.effectiveTo < assignForm.effectiveFrom
    ) {
      errs.effectiveTo = 'Ngày kết thúc phải sau hoặc bằng ngày bắt đầu.';
    }
    if (assignForm.daysOfWeek.length === 0) {
      errs.daysOfWeek = 'Vui lòng chọn ít nhất 1 ngày làm việc trong tuần.';
    }
    setAssignFormErrors(errs);
    if (Object.keys(errs).length > 0) return;

    setAssignSubmitErr('');
    setSavingAssign(true);
    try {
      await shiftApi.assign({
        employeeId: selectedEmpId,
        shiftId: assignForm.shiftId,
        effectiveFrom: assignForm.effectiveFrom,
        effectiveTo: assignForm.effectiveTo || null,
        daysOfWeek: assignForm.daysOfWeek,
      });
      setBanner('Đã gán ca làm việc cho nhân viên.');
      setAssignModalOpen(false);
      loadAssignments();
    } catch (err) {
      setAssignSubmitErr(err.message || 'Không thể gán ca làm việc.');
    } finally {
      setSavingAssign(false);
    }
  };

  const handleUnassign = async () => {
    if (!unassignTarget) return;
    setUnassigning(true);
    try {
      await shiftApi.unassign(unassignTarget.assignmentId);
      setBanner('Đã gỡ phân ca thành công.');
      setUnassignTarget(null);
      loadAssignments();
    } catch (err) {
      setAssignError(err.message || 'Không thể gỡ phân ca.');
      setUnassignTarget(null);
    } finally {
      setUnassigning(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / CA LÀM VIỆC</p>
          <h1 className="page-title">Ca làm việc &amp; Phân ca</h1>
          <p className="page-subtitle">
            Cấu hình khung giờ làm việc và phân công ca theo nhân viên
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            {tab === 'shifts' ? (
              <Button onClick={openCreateShift}>Thêm ca làm việc</Button>
            ) : (
              <Button onClick={openAssignModal} disabled={!selectedEmpId}>
                Gán ca cho nhân viên
              </Button>
            )}
          </div>
        )}
      </div>

      <div className="tab-strip" role="tablist" aria-label="Chế độ ca làm việc">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'shifts'}
          className={`tab-link ${tab === 'shifts' ? 'tab-link--active' : ''}`}
          onClick={() => setTab('shifts')}
        >
          Danh sách ca làm việc
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'assignments'}
          className={`tab-link ${tab === 'assignments' ? 'tab-link--active' : ''}`}
          onClick={() => setTab('assignments')}
        >
          Phân ca nhân viên
        </button>
      </div>

      {banner && <Banner variant="success">{banner}</Banner>}

      {tab === 'shifts' && (
        <>
          <div className="card">
            <div className="filter-bar" style={{ marginBottom: 0 }}>
              <div className="filter-field filter-field--search">
                <Input
                  label="Tìm ca làm việc"
                  placeholder="Nhập tên ca làm việc..."
                  value={keyword}
                  onChange={(e) => {
                    setKeyword(e.target.value);
                    setPage(0);
                  }}
                />
              </div>
            </div>
          </div>

          {loading && <LoadingState label="Đang tải danh sách ca làm việc..." />}
          {!loading && error && <ErrorState message={error} onRetry={loadShifts} />}
          {!loading && !error && shifts.length === 0 && (
            <EmptyState
              title="Chưa có ca làm việc"
              description="Chưa có ca nào khớp từ khóa tìm kiếm."
              action={canWrite ? <Button onClick={openCreateShift}>Thêm ca làm việc</Button> : null}
            />
          )}

          {!loading && !error && shifts.length > 0 && (
            <Table
              rowKey={(r) => r.shiftId}
              rows={shifts}
              pagination={{ page, totalPages, totalElements, onPageChange: setPage }}
              columns={[
                {
                  key: 'shiftName',
                  label: 'Ca làm việc',
                  render: (r) => (
                    <div>
                      <div style={{ fontWeight: 500 }}>
                        {r.shiftCode} · {r.shiftName}
                      </div>
                      <div className="muted-note">
                        {r.isOvernight ? 'Ca qua đêm' : 'Ca trong ngày'}
                      </div>
                    </div>
                  ),
                },
                {
                  key: 'time',
                  label: 'Khung giờ',
                  render: (r) => `${shortTime(r.startTime)} – ${shortTime(r.endTime)}`,
                },
                {
                  key: 'grace',
                  label: 'Nghỉ / Ân hạn (phút)',
                  render: (r) =>
                    `Nghỉ ${r.breakMinutes}p · Muộn ${r.lateGraceMinutes}p · Sớm ${r.earlyLeaveGraceMinutes}p`,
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
                            <Button variant="secondary" size="sm" onClick={() => openEditShift(r)}>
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
        </>
      )}

      {tab === 'assignments' && (
        <div className="stack-md">
          <div className="card">
            <div className="filter-bar" style={{ marginBottom: 0 }}>
              <div className="filter-field filter-field--search">
                {canReadEmp ? (
                  <Select
                    label="Chọn nhân viên"
                    value={selectedEmpId}
                    onChange={(e) => setSelectedEmpId(e.target.value)}
                  >
                    <option value="">Chọn nhân viên...</option>
                    {employees.map((emp) => (
                      <option key={emp.employeeId} value={emp.employeeId}>
                        {emp.employeeCode} · {emp.fullName}
                      </option>
                    ))}
                  </Select>
                ) : (
                  <Banner variant="info">
                    Tài khoản hiện tại không có quyền EMPLOYEE_READ để tải danh sách nhân viên.
                  </Banner>
                )}
              </div>
            </div>
          </div>

          {assignLoading && <LoadingState label="Đang tải lịch phân ca..." />}
          {!assignLoading && assignError && (
            <ErrorState message={assignError} onRetry={loadAssignments} />
          )}
          {!assignLoading && !assignError && selectedEmpId && assignments.length === 0 && (
            <EmptyState
              title="Chưa có phân ca nào"
              description="Nhân viên này chưa được gán ca làm việc."
              action={
                canWrite ? (
                  <Button onClick={openAssignModal}>Gán ca cho nhân viên</Button>
                ) : null
              }
            />
          )}

          {!assignLoading && !assignError && assignments.length > 0 && (
            <Table
              rowKey={(r) => r.assignmentId}
              rows={assignments}
              columns={[
                {
                  key: 'shift',
                  label: 'Ca làm việc',
                  render: (r) => (
                    <div style={{ fontWeight: 500 }}>
                      {r.shiftCode} · {r.shiftName}
                    </div>
                  ),
                },
                {
                  key: 'range',
                  label: 'Hiệu lực',
                  render: (r) =>
                    `${formatDate(r.effectiveFrom)} → ${
                      r.effectiveTo ? formatDate(r.effectiveTo) : 'Không thời hạn'
                    }`,
                },
                {
                  key: 'days',
                  label: 'Ngày làm việc',
                  render: (r) => (
                    <div className="row-actions">
                      {[...(r.daysOfWeek || [])]
                        .sort((a, b) => a - b)
                        .map((d) => (
                          <Badge key={d} variant="neutral">
                            {WEEKDAYS.find((w) => w.day === d)?.label || d}
                          </Badge>
                        ))}
                    </div>
                  ),
                },
                ...(canWrite
                  ? [
                      {
                        key: 'actions',
                        label: 'Thao tác',
                        render: (r) => (
                          <Button
                            variant="text"
                            size="sm"
                            onClick={() => setUnassignTarget(r)}
                          >
                            Gỡ phân ca
                          </Button>
                        ),
                      },
                    ]
                  : []),
              ]}
            />
          )}
        </div>
      )}

      <Modal
        open={shiftModalOpen}
        onClose={() => setShiftModalOpen(false)}
        eyebrow="CA LÀM VIỆC"
        title={editingShift ? 'Chỉnh sửa ca làm việc' : 'Thêm ca làm việc'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setShiftModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="shift-form" loading={savingShift}>
              {editingShift ? 'Lưu thay đổi' : 'Tạo ca'}
            </Button>
          </>
        }
      >
        <form id="shift-form" className="stack-md" onSubmit={handleSaveShift} noValidate>
          {shiftSubmitErr && <Banner variant="danger">{shiftSubmitErr}</Banner>}
          <div className="form-grid-2">
            <Input
              label="Mã ca"
              required
              disabled={Boolean(editingShift)}
              placeholder="CA_HC"
              value={shiftForm.shiftCode}
              onChange={(e) => {
                setShiftForm((p) => ({ ...p, shiftCode: e.target.value }));
                setShiftErrors((p) => ({ ...p, shiftCode: '' }));
              }}
              error={shiftErrors.shiftCode}
            />
            <Input
              label="Tên ca"
              required
              placeholder="Ca hành chính"
              value={shiftForm.shiftName}
              onChange={(e) => {
                setShiftForm((p) => ({ ...p, shiftName: e.target.value }));
                setShiftErrors((p) => ({ ...p, shiftName: '' }));
              }}
              error={shiftErrors.shiftName}
            />
            <Input
              label="Giờ bắt đầu"
              type="time"
              required
              value={shiftForm.startTime}
              onChange={(e) => {
                setShiftForm((p) => ({ ...p, startTime: e.target.value }));
                setShiftErrors((p) => ({ ...p, startTime: '' }));
              }}
              error={shiftErrors.startTime}
            />
            <Input
              label="Giờ kết thúc"
              type="time"
              required
              value={shiftForm.endTime}
              onChange={(e) => {
                setShiftForm((p) => ({ ...p, endTime: e.target.value }));
                setShiftErrors((p) => ({ ...p, endTime: '' }));
              }}
              error={shiftErrors.endTime}
            />
            <Input
              label="Nghỉ giữa ca (phút)"
              type="number"
              min={0}
              required
              value={shiftForm.breakMinutes}
              onChange={(e) => setShiftForm((p) => ({ ...p, breakMinutes: e.target.value }))}
              error={shiftErrors.breakMinutes}
            />
            <Input
              label="Ân hạn đi muộn (phút)"
              type="number"
              min={0}
              required
              value={shiftForm.lateGraceMinutes}
              onChange={(e) => setShiftForm((p) => ({ ...p, lateGraceMinutes: e.target.value }))}
              error={shiftErrors.lateGraceMinutes}
            />
            <Input
              label="Ân hạn về sớm (phút)"
              type="number"
              min={0}
              required
              value={shiftForm.earlyLeaveGraceMinutes}
              onChange={(e) =>
                setShiftForm((p) => ({ ...p, earlyLeaveGraceMinutes: e.target.value }))
              }
              error={shiftErrors.earlyLeaveGraceMinutes}
            />
          </div>
          <label style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', fontSize: '13px' }}>
            <input
              type="checkbox"
              checked={shiftForm.isOvernight}
              onChange={(e) => {
                setShiftForm((p) => ({ ...p, isOvernight: e.target.checked }));
                setShiftErrors((p) => ({ ...p, isOvernight: '' }));
              }}
            />
            <span>Ca làm việc qua đêm</span>
          </label>
          {shiftErrors.isOvernight && (
            <span className="field-error" role="alert">
              {shiftErrors.isOvernight}
            </span>
          )}
        </form>
      </Modal>

      <Modal
        open={Boolean(deactivateTarget)}
        onClose={() => setDeactivateTarget(null)}
        eyebrow="XÁC NHẬN"
        title="Ngưng hoạt động ca làm việc?"
        subtitle={
          deactivateTarget
            ? `${deactivateTarget.shiftCode} · ${deactivateTarget.shiftName}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setDeactivateTarget(null)}>
              Hủy
            </Button>
            <Button variant="danger" loading={deactivating} onClick={handleDeactivateShift}>
              Ngưng hoạt động
            </Button>
          </>
        }
      >
        <div className="stack-md">
          {deactivateErr && <Banner variant="danger">{deactivateErr}</Banner>}
          <p className="muted-note">
            Ca đang được gán cho nhân viên sẽ không thể tạm ngưng trước khi gỡ phân ca.
          </p>
        </div>
      </Modal>

      <Modal
        open={assignModalOpen}
        onClose={() => setAssignModalOpen(false)}
        eyebrow="PHÂN CA NHÂN VIÊN"
        title="Gán ca làm việc"
        footer={
          <>
            <Button variant="secondary" onClick={() => setAssignModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" form="assign-shift-form" loading={savingAssign}>
              Xác nhận gán ca
            </Button>
          </>
        }
      >
        <form id="assign-shift-form" className="stack-md" onSubmit={handleCreateAssignment} noValidate>
          {assignSubmitErr && <Banner variant="danger">{assignSubmitErr}</Banner>}
          <Select
            label="Ca làm việc"
            required
            value={assignForm.shiftId}
            onChange={(e) => {
              setAssignForm((p) => ({ ...p, shiftId: e.target.value }));
              setAssignFormErrors((p) => ({ ...p, shiftId: '' }));
            }}
            error={assignFormErrors.shiftId}
          >
            <option value="">Chọn ca làm việc</option>
            {allActiveShifts.map((s) => (
              <option key={s.shiftId} value={s.shiftId}>
                {s.shiftCode} · {s.shiftName} ({shortTime(s.startTime)}–{shortTime(s.endTime)})
              </option>
            ))}
          </Select>
          <div className="form-grid-2">
            <Input
              label="Hiệu lực từ ngày"
              type="date"
              required
              value={assignForm.effectiveFrom}
              onChange={(e) => {
                setAssignForm((p) => ({ ...p, effectiveFrom: e.target.value }));
                setAssignFormErrors((p) => ({ ...p, effectiveFrom: '' }));
              }}
              error={assignFormErrors.effectiveFrom}
            />
            <Input
              label="Đến ngày (để trống nếu dài hạn)"
              type="date"
              value={assignForm.effectiveTo}
              onChange={(e) => {
                setAssignForm((p) => ({ ...p, effectiveTo: e.target.value }));
                setAssignFormErrors((p) => ({ ...p, effectiveTo: '' }));
              }}
              error={assignFormErrors.effectiveTo}
            />
          </div>
          <div className="stack-sm">
            <span className="field-label">Các ngày làm việc trong tuần *</span>
            <div className="row-actions">
              {WEEKDAYS.map((w) => (
                <label
                  key={w.day}
                  style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '13px' }}
                >
                  <input
                    type="checkbox"
                    checked={assignForm.daysOfWeek.includes(w.day)}
                    onChange={() => toggleDay(w.day)}
                  />
                  <span>{w.label}</span>
                </label>
              ))}
            </div>
            {assignFormErrors.daysOfWeek && (
              <span className="field-error" role="alert">
                {assignFormErrors.daysOfWeek}
              </span>
            )}
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(unassignTarget)}
        onClose={() => setUnassignTarget(null)}
        eyebrow="XÁC NHẬN"
        title="Gỡ phân ca nhân viên?"
        subtitle={
          unassignTarget
            ? `${unassignTarget.shiftCode} · ${unassignTarget.shiftName}`
            : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setUnassignTarget(null)}>
              Hủy
            </Button>
            <Button variant="danger" loading={unassigning} onClick={handleUnassign}>
              Gỡ phân ca
            </Button>
          </>
        }
      >
        <p className="muted-note">
          Lịch chấm công đã ghi nhận trong quá khứ vẫn được giữ nguyên.
        </p>
      </Modal>
    </div>
  );
}
