import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ignoreForbidden } from '../api/client';
import { departmentApi, employeeApi, positionApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { Button } from '../components/ui/Button';
import { Input, Select, Textarea } from '../components/ui/FormControls';
import { Modal } from '../components/ui/Modal';
import { Banner, ErrorState, LoadingState } from '../components/ui/StateBlocks';
import { USE_MOCK } from '../config/env';

export function EmployeeFormPage() {
  const { id } = useParams();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const { hasPermission } = useAuth();
  const canReadDept = hasPermission('DEPARTMENT_READ');
  const canReadPos = hasPermission('POSITION_READ');

  const [departments, setDepartments] = useState([]);
  const [positions, setPositions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');

  const [form, setForm] = useState({
    employeeCode: '',
    fullName: '',
    email: '',
    password: '',
    phone: '',
    cccdNumber: '',
    dateOfBirth: '',
    gender: '',
    address: '',
    hireDate: '',
    terminationDate: '',
    departmentId: '',
    positionId: '',
  });
  const [errors, setErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [savedEmployee, setSavedEmployee] = useState(null);

  const loadInitial = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const [deptRes, posRes, empRes] = await Promise.all([
        canReadDept
          ? ignoreForbidden(departmentApi.search({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
        canReadPos
          ? ignoreForbidden(positionApi.search({ page: 0, size: 100 }), { content: [] })
          : Promise.resolve({ content: [] }),
        isEdit ? employeeApi.get(id) : Promise.resolve(null),
      ]);
      setDepartments(deptRes?.content || []);
      setPositions(posRes?.content || []);

      if (empRes) {
        setForm({
          employeeCode: empRes.employeeCode || '',
          fullName: empRes.fullName || '',
          email: empRes.email || '',
          password: '',
          phone: empRes.phone || '',
          cccdNumber: empRes.cccdNumber || '',
          dateOfBirth: empRes.dateOfBirth || '',
          gender: empRes.gender || '',
          address: empRes.address || '',
          hireDate: empRes.hireDate || '',
          terminationDate: empRes.terminationDate || '',
          departmentId: empRes.departmentId || '',
          positionId: empRes.positionId || '',
        });
      }
    } catch (err) {
      setLoadError(err.message || 'Không thể tải dữ liệu biểu mẫu.');
    } finally {
      setLoading(false);
    }
  }, [id, isEdit, canReadDept, canReadPos]);

  useEffect(() => {
    loadInitial();
  }, [loadInitial]);

  const setField = (key, value) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setErrors((prev) => ({ ...prev, [key]: '' }));
  };

  const validate = () => {
    const errs = {};
    if (!isEdit && !form.employeeCode.trim()) {
      errs.employeeCode = 'Vui lòng nhập mã nhân viên.';
    }
    if (!form.fullName.trim()) {
      errs.fullName = 'Vui lòng nhập họ và tên.';
    }
    if (!form.email.trim()) {
      errs.email = 'Vui lòng nhập email.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      errs.email = 'Email không đúng định dạng.';
    }
    if (!isEdit) {
      if (!USE_MOCK && (!form.password || form.password.length < 8)) {
        errs.password = 'Backend yêu cầu mật khẩu khởi tạo tối thiểu 8 ký tự.';
      }
      if (!form.hireDate) {
        errs.hireDate = 'Vui lòng chọn ngày vào làm.';
      }
    } else if (form.terminationDate && form.hireDate && form.terminationDate < form.hireDate) {
      errs.terminationDate = 'Ngày nghỉ việc phải sau ngày vào làm.';
    }
    if (form.cccdNumber.trim() && !/^\d{12}$/.test(form.cccdNumber.trim())) {
      errs.cccdNumber = 'Số CCCD phải gồm đúng 12 chữ số.';
    }
    setErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSubmitError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      let result;
      if (isEdit) {
        result = await employeeApi.update(id, {
          departmentId: form.departmentId || '',
          positionId: form.positionId || '',
          fullName: form.fullName.trim(),
          email: form.email.trim(),
          phone: form.phone.trim() || null,
          cccdNumber: form.cccdNumber.trim() || null,
          dateOfBirth: form.dateOfBirth || null,
          gender: form.gender || null,
          address: form.address.trim() || null,
          terminationDate: form.terminationDate || null,
        });
      } else {
        result = await employeeApi.create({
          employeeCode: form.employeeCode.trim(),
          fullName: form.fullName.trim(),
          email: form.email.trim(),
          password: form.password || 'TempPass@123',
          hireDate: form.hireDate,
          departmentId: form.departmentId || null,
          positionId: form.positionId || null,
          phone: form.phone.trim() || null,
          cccdNumber: form.cccdNumber.trim() || null,
          dateOfBirth: form.dateOfBirth || null,
          gender: form.gender || null,
          address: form.address.trim() || null,
        });
      }
      setSavedEmployee(result);
    } catch (err) {
      setSubmitError(err.message || 'Không thể lưu hồ sơ nhân viên.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="stack-lg">
      <div className="page-header">
        <div className="page-header-copy">
          <p className="page-eyebrow">NHÂN VIÊN</p>
          <h1 className="page-title">{isEdit ? 'Chỉnh sửa hồ sơ' : 'Thêm nhân viên'}</h1>
          <p className="page-subtitle">Các trường có dấu * là bắt buộc.</p>
        </div>
        <div className="page-actions">
          <Link to={isEdit ? `/employees/${id}` : '/employees'}>
            <Button variant="secondary">Hủy</Button>
          </Link>
        </div>
      </div>

      {loading && <LoadingState label="Đang tải biểu mẫu..." />}
      {!loading && loadError && <ErrorState message={loadError} onRetry={loadInitial} />}

      {!loading && !loadError && (
        <form className="card stack-lg" onSubmit={handleSubmit} noValidate>
          {submitError && <Banner variant="danger">{submitError}</Banner>}

          <div className="form-grid-2">
            <Input
              label="Mã nhân viên"
              required
              disabled={isEdit}
              placeholder="NV0099"
              value={form.employeeCode}
              onChange={(e) => setField('employeeCode', e.target.value)}
              error={errors.employeeCode}
              hint={isEdit ? 'Mã nhân viên không thay đổi sau khi tạo.' : ''}
            />

            <Input
              label="Họ và tên"
              required
              placeholder="Nguyễn Văn An"
              value={form.fullName}
              onChange={(e) => setField('fullName', e.target.value)}
              error={errors.fullName}
            />

            <Input
              label="Email"
              type="email"
              required
              placeholder="an.nguyen@hrm.vn"
              value={form.email}
              onChange={(e) => setField('email', e.target.value)}
              error={errors.email}
            />

            {!isEdit && (
              <Input
                label="Mật khẩu khởi tạo"
                type="password"
                required={!USE_MOCK}
                placeholder="Tối thiểu 8 ký tự"
                value={form.password}
                onChange={(e) => setField('password', e.target.value)}
                error={errors.password}
                hint="Backend POST /employees yêu cầu mật khẩu khởi tạo khi tạo hồ sơ (xem API_GAPS.md)."
              />
            )}

            <Input
              label="Ngày sinh"
              type="date"
              value={form.dateOfBirth}
              onChange={(e) => setField('dateOfBirth', e.target.value)}
            />

            <Select
              label="Giới tính"
              value={form.gender}
              onChange={(e) => setField('gender', e.target.value)}
            >
              <option value="">Chọn giới tính</option>
              <option value="Nam">Nam</option>
              <option value="Nữ">Nữ</option>
              <option value="Khác">Khác</option>
            </Select>

            <Input
              label="Số điện thoại"
              placeholder="0901 234 567"
              value={form.phone}
              onChange={(e) => setField('phone', e.target.value)}
            />

            <Input
              label="Số CCCD"
              placeholder="12 chữ số (tùy chọn)"
              maxLength={12}
              inputMode="numeric"
              value={form.cccdNumber}
              onChange={(e) => setField('cccdNumber', e.target.value)}
              error={errors.cccdNumber}
              hint="Định dạng CCCD chuẩn gồm 12 chữ số."
            />

            <Input
              label="Ngày vào làm"
              type="date"
              required={!isEdit}
              disabled={isEdit}
              value={form.hireDate}
              onChange={(e) => setField('hireDate', e.target.value)}
              error={errors.hireDate}
            />

            {isEdit && (
              <Input
                label="Ngày nghỉ việc"
                type="date"
                value={form.terminationDate}
                onChange={(e) => setField('terminationDate', e.target.value)}
                error={errors.terminationDate}
                hint="Chỉ nhập nếu nhân viên đã nghỉ việc."
              />
            )}

            <Select
              label="Phòng ban"
              value={form.departmentId}
              onChange={(e) => setField('departmentId', e.target.value)}
            >
              <option value="">Chưa gán phòng ban</option>
              {departments.map((d) => (
                <option key={d.departmentId} value={d.departmentId}>
                  {d.departmentName}
                </option>
              ))}
            </Select>

            <Select
              label="Chức vụ"
              value={form.positionId}
              onChange={(e) => setField('positionId', e.target.value)}
            >
              <option value="">Chưa gán chức vụ</option>
              {positions.map((p) => (
                <option key={p.positionId} value={p.positionId}>
                  {p.positionName}
                </option>
              ))}
            </Select>
          </div>

          <Textarea
            label="Địa chỉ"
            placeholder="Địa chỉ liên hệ..."
            value={form.address}
            onChange={(e) => setField('address', e.target.value)}
          />

          <p className="muted-note">
            Mã nhân viên và email phải duy nhất. Dữ liệu được lưu trực tiếp qua API nhân viên.
          </p>

          <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
            <Button
              variant="secondary"
              onClick={() => navigate(isEdit ? `/employees/${id}` : '/employees')}
            >
              Hủy
            </Button>
            <Button type="submit" loading={submitting}>
              {isEdit ? 'Lưu thay đổi' : 'Tạo nhân viên'}
            </Button>
          </div>
        </form>
      )}

      <Modal
        open={Boolean(savedEmployee)}
        onClose={() => navigate(`/employees/${savedEmployee?.employeeId || ''}`)}
        eyebrow="HOÀN TẤT"
        title="Đã lưu hồ sơ"
        subtitle={
          savedEmployee ? `${savedEmployee.fullName} · ${savedEmployee.employeeCode}` : ''
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => navigate('/employees')}>
              Về danh sách
            </Button>
            <Button onClick={() => navigate(`/employees/${savedEmployee.employeeId}`)}>
              Xem hồ sơ nhân viên
            </Button>
          </>
        }
      >
        <p className="muted-note">
          Thông tin hồ sơ nhân viên đã được lưu thành công vào hệ thống.
        </p>
      </Modal>
    </div>
  );
}
