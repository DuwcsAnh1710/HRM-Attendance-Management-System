import { useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../api/services';
import { useAuth } from '../auth/useAuth';
import { AuthPageLayout } from '../components/layout/AuthPageLayout';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Banner } from '../components/ui/StateBlocks';

const INVALID_LINK = 'Liên kết đặt lại mật khẩu không hợp lệ, đã hết hạn hoặc đã được sử dụng.';

function ResetForm({ token }) {
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [fields, setFields] = useState({});
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const pending = useRef(false);
  const { clearSession } = useAuth();
  const navigate = useNavigate();

  async function submit(event) {
    event.preventDefault();
    if (pending.current) return;
    const validation = {};
    if (password.trim() === '' || password.length < 8) {
      validation.password = 'Mật khẩu cần tối thiểu 8 ký tự.';
    } else if (new TextEncoder().encode(password).length > 72) {
      validation.password = 'Mật khẩu không được vượt quá 72 byte.';
    }
    if (!confirmation || confirmation !== password) {
      validation.confirmation = 'Mật khẩu xác nhận phải khớp với mật khẩu mới.';
    }
    setFields(validation);
    setError('');
    if (Object.keys(validation).length) return;
    pending.current = true;
    setLoading(true);
    try {
      await authApi.resetPassword(token, password);
      clearSession();
      navigate('/reset-password', { replace: true, state: { passwordReset: true } });
    } catch (failure) {
      if (failure.code === 1098) setError(INVALID_LINK);
      else if (failure.status === 429) setError('Bạn đã thử quá nhiều lần. Vui lòng thử lại sau vài phút.');
      else setError(failure.message || 'Chưa thể đặt lại mật khẩu. Vui lòng thử lại.');
    } finally {
      pending.current = false;
      setLoading(false);
    }
  }

  return (
    <form className="login-form-box" onSubmit={submit} noValidate>
      {error && <Banner variant="danger">{error}</Banner>}
      <Input label="Mật khẩu mới" type="password" required autoComplete="new-password"
        value={password} onChange={(event) => setPassword(event.target.value)}
        error={fields.password} disabled={loading} />
      <Input label="Xác nhận mật khẩu mới" type="password" required autoComplete="new-password"
        value={confirmation} onChange={(event) => setConfirmation(event.target.value)}
        error={fields.confirmation} disabled={loading} />
      <Button type="submit" fullWidth loading={loading}>Đặt lại mật khẩu</Button>
      {error && <Link className="login-inline-link" to="/forgot-password">Yêu cầu liên kết mới</Link>}
    </form>
  );
}

export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token');
  const { state } = useLocation();

  return (
    <AuthPageLayout>
      <div className="login-form-box">
        <h1 className="page-title">Đặt lại mật khẩu</h1>
        {state?.passwordReset ? (
          <>
            <Banner>Đổi mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.</Banner>
            <Link className="btn btn--primary" to="/login" replace>Về trang đăng nhập</Link>
          </>
        ) : /^[A-Za-z0-9_-]{43}$/.test(token ?? '') ? (
          <ResetForm key={token} token={token} />
        ) : (
          <>
            <Banner variant="danger">{INVALID_LINK}</Banner>
            <Link className="btn btn--primary" to="/forgot-password">Yêu cầu liên kết mới</Link>
          </>
        )}
      </div>
    </AuthPageLayout>
  );
}
