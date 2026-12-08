import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../api/services';
import { AuthPageLayout } from '../components/layout/AuthPageLayout';
import { Button } from '../components/ui/Button';
import { Input } from '../components/ui/FormControls';
import { Banner } from '../components/ui/StateBlocks';

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [fieldError, setFieldError] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const pending = useRef(false);

  async function submit(event) {
    event.preventDefault();
    if (pending.current) return;
    const address = email.trim();
    setError('');
    if (address.length > 150 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(address)) {
      setFieldError('Vui lòng nhập địa chỉ email hợp lệ.');
      return;
    }
    setFieldError('');
    pending.current = true;
    setLoading(true);
    try {
      await authApi.forgotPassword(address);
      setSubmitted(true);
    } catch (failure) {
      setError(failure.status === 429
        ? 'Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau vài phút.'
        : failure.message || 'Chưa thể gửi yêu cầu. Vui lòng thử lại.');
    } finally {
      pending.current = false;
      setLoading(false);
    }
  }

  return (
    <AuthPageLayout>
      <div className="login-form-box">
        <h1 className="page-title">Quên mật khẩu</h1>
        {submitted ? (
          <Banner>Nếu email tồn tại trong hệ thống, liên kết đặt lại mật khẩu đã được gửi. Vui lòng kiểm tra hộp thư.</Banner>
        ) : (
          <form className="login-form-box" onSubmit={submit} noValidate>
            {error && <Banner variant="danger">{error}</Banner>}
            <Input label="Email tài khoản" type="email" required autoComplete="email"
              value={email} onChange={(event) => setEmail(event.target.value)} error={fieldError} disabled={loading} />
            <Button type="submit" fullWidth loading={loading}>Gửi liên kết đặt lại mật khẩu</Button>
          </form>
        )}
        <Link className={submitted ? 'btn btn--primary' : 'login-inline-link'} to="/login">Quay lại đăng nhập</Link>
      </div>
    </AuthPageLayout>
  );
}
