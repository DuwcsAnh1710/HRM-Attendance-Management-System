import { useCallback, useEffect, useState } from 'react';
import { ignoreForbidden } from '../api/client';
import { employeeApi, leaveApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Button } from '../components/ui/Button';
import { Input, Select } from '../components/ui/FormControls';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { Table } from '../components/ui/Table';

export function LeaveBalancesPage() {
  const { hasPermission } = useAuth();
  const canReadEmp = hasPermission('EMPLOYEE_READ');

  const [employees, setEmployees] = useState([]);
  const [leaveTypes, setLeaveTypes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [form, setForm] = useState({
    employeeId: '',
    leaveTypeId: '',
    year: String(new Date().getFullYear()),
    days: '12',
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitErr, setSubmitErr] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [saving, setSaving] = useState(false);
  const [recentResults, setRecentResults] = useState([]);

  const loadInit = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [empRes, typeRes] = await Promise.all([
        canReadEmp
          ? ignoreForbidden(employeeApi.search({ page: 0, size: 200 }), { content: [] })
          : Promise.resolve({ content: [] }),
        leaveApi.types(),
      ]);
      const empList = (empRes?.content || []).filter((e) => e.status === 'ACTIVE');
      const types = Array.isArray(typeRes) ? typeRes : [];
      setEmployees(empList);
      setLeaveTypes(types);
      setForm((prev) => ({
        ...prev,
        employeeId: prev.employeeId || empList[0]?.employeeId || '',
        leaveTypeId: prev.leaveTypeId || types[0]?.leaveTypeId || '',
      }));
    } catch (err) {
      setError(err.message || 'Không thể tải danh mục nhân viên và loại nghỉ phép.');
    } finally {
      setLoading(false);
    }
  }, [canReadEmp]);

  useEffect(() => {
    loadInit();
  }, [loadInit]);

  const validate = () => {
    const errs = {};
    if (!form.employeeId) errs.employeeId = 'Vui lòng chọn nhân viên.';
    if (!form.leaveTypeId) errs.leaveTypeId = 'Vui lòng chọn loại nghỉ phép.';
    const yearNum = Number(form.year);
    if (!Number.isInteger(yearNum) || yearNum < 2000 || yearNum > 2200) {
      errs.year = 'Năm áp dụng phải từ 2000 đến 2200.';
    }
    const daysNum = Number(form.days);
    if (Number.isNaN(daysNum) || daysNum <= 0) {
      errs.days = 'Số ngày phép phải lớn hơn 0.';
    }
    setFormErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSubmitErr('');
    setSuccessMsg('');
    if (!validate()) return;
    setSaving(true);
    try {
      const res = await leaveApi.allocate({
        employeeId: form.employeeId,
        leaveTypeId: form.leaveTypeId,
        year: Number(form.year),
        days: Number(form.days),
      });
      const emp = employees.find((item) => item.employeeId === form.employeeId);
      setSuccessMsg(
        `Đã cấp/cập nhật ${res?.allocatedDays ?? form.days} ngày (${res?.typeName || ''}) năm ${form.year} cho ${emp?.fullName || form.employeeId}.`,
      );
      setRecentResults((prev) => [
        {
          rowId: `${form.employeeId}-${form.leaveTypeId}-${form.year}-${Date.now()}`,
          employeeName: emp?.fullName || form.employeeId,
          employeeCode: emp?.employeeCode || '—',
          year: form.year,
          typeCode: res?.typeCode,
          typeName: res?.typeName,
          allocatedDays: res?.allocatedDays,
          usedDays: res?.usedDays,
          remainingDays: res?.remainingDays,
        },
        ...prev,
      ]);
    } catch (err) {
      setSubmitErr(err.message || 'Không thể cấp hạn mức nghỉ phép.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">QUẢN LÝ / HẠN MỨC NGHỈ PHÉP</p>
          <h1 className="page-title">Cấp hạn mức nghỉ phép năm</h1>
          <p className="page-subtitle">
            Thiết lập hoặc điều chỉnh số ngày phép năm cho từng nhân viên (ghi nhận vào sổ cái phép)
          </p>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải danh mục nhân viên và loại nghỉ..." />}
      {!loading && error && <ErrorState message={error} onRetry={loadInit} />}

      {!loading && !error && (
        <>
          <form className="card stack-md" onSubmit={handleSubmit} noValidate>
            {submitErr && <Banner variant="danger">{submitErr}</Banner>}
            {successMsg && <Banner variant="success">{successMsg}</Banner>}

            <div className="form-grid-2">
              <Select
                label="Nhân viên"
                required
                value={form.employeeId}
                onChange={(e) => {
                  setForm((p) => ({ ...p, employeeId: e.target.value }));
                  setFormErrors((p) => ({ ...p, employeeId: '' }));
                }}
                error={formErrors.employeeId}
              >
                <option value="">Chọn nhân viên</option>
                {employees.map((emp) => (
                  <option key={emp.employeeId} value={emp.employeeId}>
                    {emp.employeeCode} · {emp.fullName}
                  </option>
                ))}
              </Select>

              <Select
                label="Loại nghỉ phép"
                required
                value={form.leaveTypeId}
                onChange={(e) => {
                  setForm((p) => ({ ...p, leaveTypeId: e.target.value }));
                  setFormErrors((p) => ({ ...p, leaveTypeId: '' }));
                }}
                error={formErrors.leaveTypeId}
              >
                <option value="">Chọn loại nghỉ</option>
                {leaveTypes.map((lt) => (
                  <option key={lt.leaveTypeId} value={lt.leaveTypeId}>
                    {lt.typeName || lt.typeCode}
                  </option>
                ))}
              </Select>

              <Input
                label="Năm áp dụng"
                type="number"
                min={2000}
                max={2200}
                required
                value={form.year}
                onChange={(e) => {
                  setForm((p) => ({ ...p, year: e.target.value }));
                  setFormErrors((p) => ({ ...p, year: '' }));
                }}
                error={formErrors.year}
              />

              <Input
                label="Tổng số ngày cấp trong năm"
                type="number"
                step="0.5"
                min="0.5"
                required
                value={form.days}
                onChange={(e) => {
                  setForm((p) => ({ ...p, days: e.target.value }));
                  setFormErrors((p) => ({ ...p, days: '' }));
                }}
                error={formErrors.days}
                hint="Nếu nhân viên đã có hạn mức năm này, số ngày nhập là tổng hạn mức mới (không trùng giá trị cũ)."
              />
            </div>

            <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
              <Button type="submit" loading={saving}>
                Lưu hạn mức phép
              </Button>
            </div>
          </form>

          {recentResults.length > 0 && (
            <section className="stack-md">
              <h2 className="section-title">Hạn mức vừa cập nhật trong phiên</h2>
              <Table
                rowKey={(r) => r.rowId}
                rows={recentResults}
                columns={[
                  {
                    key: 'employee',
                    label: 'Nhân viên',
                    render: (r) => (
                      <div>
                        <div style={{ fontWeight: 500 }}>{r.employeeName}</div>
                        <div className="muted-note">{r.employeeCode}</div>
                      </div>
                    ),
                  },
                  { key: 'year', label: 'Năm' },
                  {
                    key: 'type',
                    label: 'Loại nghỉ',
                    render: (r) => r.typeName || r.typeCode,
                  },
                  { key: 'allocatedDays', label: 'Đã cấp' },
                  { key: 'usedDays', label: 'Đã dùng' },
                  { key: 'remainingDays', label: 'Còn lại' },
                ]}
              />
            </section>
          )}

          <Banner variant="info">
            Lưu ý API: Backend hiện cung cấp API tra cứu hạn mức cho bản thân (GET /leave-balances) và API cấp hạn mức cho nhân viên (POST /leave-balances/allocate), chưa có endpoint liệt kê hạn mức toàn công ty (xem API_GAPS.md).
          </Banner>
        </>
      )}
    </div>
  );
}
