import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { departmentApi, employeeApi, positionApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Input, Select } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, EmptyState, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';
import { USE_MOCK } from '../config/env';
import { formatDate } from '../utils/format';

const EMPLOYEE_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang làm việc' },
  { value: 'ON_LEAVE', label: 'Đang nghỉ phép' },
  { value: 'INACTIVE', label: 'Tạm ngưng' },
  { value: 'TERMINATED', label: 'Đã nghỉ việc' },
];

export function EmployeesPage() {
  const { hasPermission } = useAuth();
  const navigate = useNavigate();
  const canWrite = hasPermission('EMPLOYEE_WRITE');
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const canReadPos = hasPermission('POSITION_READ');

  const [keyword, setKeyword] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [departments, setDepartments] = useState([]);
  const [positions, setPositions] = useState([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [bannerMsg, setBannerMsg] = useState('');

  const [statusTarget, setStatusTarget] = useState(null);
  const [newStatus, setNewStatus] = useState('ACTIVE');
  const [savingStatus, setSavingStatus] = useState(false);
  const [statusErr, setStatusErr] = useState('');

  useEffect(() => {
    Promise.all([
      canReadDept
        ? departmentApi.search({ page: 0, size: 100 }).catch(() => ({ content: [] }))
        : Promise.resolve({ content: [] }),
      canReadPos
        ? positionApi.search({ page: 0, size: 100 }).catch(() => ({ content: [] }))
        : Promise.resolve({ content: [] }),
    ]).then(([deptRes, posRes]) => {
      setDepartments(deptRes?.content || []);
      setPositions(posRes?.content || []);
    });
  }, [canReadDept, canReadPos]);

  const deptMap = useMemo(
    () => Object.fromEntries(departments.map((d) => [d.departmentId, d.departmentName])),
    [departments],
  );
  const posMap = useMemo(
    () => Object.fromEntries(positions.map((p) => [p.positionId, p.positionName])),
    [positions],
  );

  const loadEmployees = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const activeFilters = [keyword.trim(), departmentId, statusFilter].filter(Boolean).length;
      const multiFilterReal = !USE_MOCK && activeFilters > 1;
      const res = await employeeApi.search({
        keyword: keyword.trim() || undefined,
        departmentId: departmentId || undefined,
        status: statusFilter || undefined,
        page: multiFilterReal ? 0 : page,
        size: multiFilterReal ? 200 : 20,
      });
      let content = res?.content || [];
      if (multiFilterReal) {
        const kw = keyword.trim().toLowerCase();
        content = content.filter((e) => {
          if (departmentId && e.departmentId !== departmentId) return false;
          if (statusFilter && e.status !== statusFilter) return false;
          if (
            kw &&
            !e.fullName?.toLowerCase().includes(kw) &&
            !e.email?.toLowerCase().includes(kw) &&
            !e.employeeCode?.toLowerCase().includes(kw)
          ) {
            return false;
          }
          return true;
        });
        const pageSlice = content.slice(page * 20, page * 20 + 20);
        setRows(pageSlice);
        setTotalElements(content.length);
        setTotalPages(Math.max(1, Math.ceil(content.length / 20)));
      } else {
        setRows(content);
        setTotalElements(res?.totalElements ?? content.length);
        setTotalPages(res?.totalPages ?? 1);
      }
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách nhân viên.');
    } finally {
      setLoading(false);
    }
  }, [keyword, departmentId, statusFilter, page]);

  useEffect(() => {
    loadEmployees();
  }, [loadEmployees]);

  const openStatusModal = (emp) => {
    setStatusTarget(emp);
    setNewStatus(emp.status || 'ACTIVE');
    setStatusErr('');
  };

  const handleSaveStatus = async (e) => {
    e.preventDefault();
    if (!statusTarget) return;
    setSavingStatus(true);
    setStatusErr('');
    try {
      await employeeApi.updateStatus(statusTarget.employeeId, newStatus);
      setBannerMsg(`Đã cập nhật trạng thái làm việc cho ${statusTarget.fullName}.`);
      setStatusTarget(null);
      loadEmployees();
    } catch (err) {
      setStatusErr(err.message || 'Không thể cập nhật trạng thái nhân viên.');
    } finally {
      setSavingStatus(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / NHÂN VIÊN</p>
          <h1 className="page-title">Hồ sơ nhân viên</h1>
          <p className="page-subtitle">
            Tra cứu, cập nhật và theo dõi trạng thái làm việc · {totalElements} nhân viên
          </p>
        </div>
        {canWrite && (
          <div className="page-actions">
            <Button onClick={() => navigate('/employees/new')}>Thêm nhân viên</Button>
          </div>
        )}
      </div>

      {bannerMsg && <Banner variant="success">{bannerMsg}</Banner>}

      <div className="card">
        <div className="filter-bar">
          <div className="filter-field filter-field--search">
            <Input
              label="Tìm kiếm"
              placeholder="Nhập tên, mã nhân viên hoặc email..."
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
            />
          </div>
          <div className="filter-field">
            <Select
              label="Phòng ban"
              value={departmentId}
              onChange={(e) => {
                setDepartmentId(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Tất cả phòng ban</option>
              {departments.map((d) => (
                <option key={d.departmentId} value={d.departmentId}>
                  {d.departmentName}
                </option>
              ))}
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
              <option value="">Tất cả trạng thái</option>
              {EMPLOYEE_STATUS_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </Select>
          </div>
          {(keyword || departmentId || statusFilter) && (
            <Button
              variant="secondary"
              onClick={() => {
                setKeyword('');
                setDepartmentId('');
                setStatusFilter('');
                setPage(0);
              }}
            >
              Xóa lọc
            </Button>
          )}
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh sách nhân viên..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadEmployees} />}

      {!loading && !error && rows.length === 0 && (
        <EmptyState
          title="Không tìm thấy nhân viên phù hợp"
          description="Thử thay đổi từ khóa tìm kiếm hoặc bộ lọc phòng ban/trạng thái."
          action={
            canWrite ? (
              <Button onClick={() => navigate('/employees/new')}>Thêm nhân viên mới</Button>
            ) : null
          }
        />
      )}

      {!loading && !error && rows.length > 0 && (
        <Table
          rowKey={(r) => r.employeeId}
          rows={rows}
          pagination={{
            page,
            totalPages,
            totalElements,
            onPageChange: setPage,
          }}
          columns={[
            {
              key: 'fullName',
              label: 'Nhân viên',
              render: (r) => (
                <div>
                  <Link
                    to={`/employees/${r.employeeId}`}
                    style={{ fontWeight: 500, color: 'var(--brand)' }}
                  >
                    {r.fullName}
                  </Link>
                  <div className="muted-note">
                    {r.employeeCode} · {r.email}
                  </div>
                </div>
              ),
            },
            {
              key: 'org',
              label: 'Phòng ban / Chức vụ',
              render: (r) => (
                <div>
                  <div>{deptMap[r.departmentId] || '—'}</div>
                  <div className="muted-note">{posMap[r.positionId] || '—'}</div>
                </div>
              ),
            },
            {
              key: 'hireDate',
              label: 'Ngày vào làm',
              render: (r) => formatDate(r.hireDate),
            },
            {
              key: 'status',
              label: 'Trạng thái',
              render: (r) => <StatusBadge status={r.status} />,
            },
            {
              key: 'actions',
              label: 'Thao tác',
              render: (r) => (
                <div className="row-actions">
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => navigate(`/employees/${r.employeeId}`)}
                  >
                    Xem hồ sơ
                  </Button>
                  {canWrite && (
                    <>
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => navigate(`/employees/${r.employeeId}/edit`)}
                      >
                        Sửa
                      </Button>
                      <Button
                        variant="text"
                        size="sm"
                        onClick={() => openStatusModal(r)}
                      >
                        Trạng thái
                      </Button>
                    </>
                  )}
                </div>
              ),
            },
          ]}
        />
      )}

      <Modal
        open={Boolean(statusTarget)}
        onClose={() => setStatusTarget(null)}
        eyebrow="HỒ SƠ NHÂN VIÊN"
        title="Đổi trạng thái làm việc"
        subtitle={
          statusTarget ? `${statusTarget.fullName} · ${statusTarget.employeeCode}` : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setStatusTarget(null)}>
              Hủy
            </Button>
            <Button type="submit" form="employee-status-form" loading={savingStatus}>
              Cập nhật trạng thái
            </Button>
          </>
        }
      >
        <form id="employee-status-form" className="stack-md" onSubmit={handleSaveStatus}>
          {statusErr && <Banner variant="danger">{statusErr}</Banner>}
          <Select
            label="Trạng thái mới"
            required
            value={newStatus}
            onChange={(e) => setNewStatus(e.target.value)}
          >
            {EMPLOYEE_STATUS_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </Select>
          <p className="muted-note">
            Lịch sử chấm công và nghỉ phép được giữ nguyên. Thao tác này không xóa dữ liệu lịch sử.
          </p>
        </form>
      </Modal>
    </div>
  );
}
