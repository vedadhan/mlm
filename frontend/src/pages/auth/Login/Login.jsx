import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import { CheckboxField, TextField } from '@/components/common/Form/Form';
import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import { DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD } from '@/mocks/db';

import styles from '../auth.module.scss';
import LoginSwitch from '../LoginSwitch';

export default function Login() {
  useDocumentTitle('Member Login');
  const { login, isMember } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ userId: '', password: '', remember: true });
  const [error, setError] = useState('');
  const [pending, setPending] = useState(false);

  if (isMember) return <Navigate to={ROUTES.MEMBER_DASHBOARD} replace />;

  const update = (field) => (event) =>
    setForm((f) => ({
      ...f,
      [field]: event.target.type === 'checkbox' ? event.target.checked : event.target.value,
    }));

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setPending(true);
    try {
      await login(form);
      navigate(location.state?.from ?? ROUTES.MEMBER_DASHBOARD, { replace: true });
    } catch (err) {
      setError(err.message);
      setPending(false);
    }
  };

  return (
    <>
      <LoginSwitch />
      <div className={styles.head}>
        <Logo size={56} className={styles.logo} />
        <h1 className={styles.title}>Welcome back</h1>
        <p className={styles.subtitle}>Sign in to continue to your member account.</p>
      </div>

      <form className={styles.form} onSubmit={handleSubmit} noValidate>
        <TextField
          label="Member ID or Email"
          placeholder="Enter your member ID or email"
          value={form.userId}
          onChange={update('userId')}
          autoComplete="username"
          required
        />
        <TextField
          label="Password"
          type="password"
          placeholder="Enter your password"
          value={form.password}
          onChange={update('password')}
          autoComplete="current-password"
          error={error}
          required
        />
        <div className={styles.row}>
          <CheckboxField label="Remember me" checked={form.remember} onChange={update('remember')} />
          <Link to={ROUTES.FORGOT_PASSWORD}>Forgot password?</Link>
        </div>
        <Button type="submit" size="lg" fullWidth loading={pending} disabled={!form.userId || !form.password}>
          Sign in
        </Button>
      </form>

      <p className={styles.alt}>
        Login details are issued by the Ayuvexa admin. New to Ayuvexa?{' '}
        <Link to={ROUTES.REGISTER}>Request to join</Link>
      </p>

      <div className={styles.demo}>
        <strong>Demo member login</strong>
        <br />
        Member ID: {DEMO_MEMBER_ID} · Password: {DEMO_MEMBER_PASSWORD}
        <br />
        <button
          type="button"
          onClick={() => setForm((f) => ({ ...f, userId: DEMO_MEMBER_ID, password: DEMO_MEMBER_PASSWORD }))}
        >
          Fill demo credentials
        </button>
      </div>

      <p className={styles.alt}>
        <span className={styles.terms}>
          By continuing, you agree to the Terms &amp; Conditions and Privacy Policy.
        </span>
      </p>
    </>
  );
}
