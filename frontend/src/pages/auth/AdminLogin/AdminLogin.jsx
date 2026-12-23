import { ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import { TextField } from '@/components/common/Form/Form';
import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import { DEMO_ADMIN } from '@/mocks/db';

import styles from '../auth.module.scss';
import LoginSwitch from '../LoginSwitch';

export default function AdminLogin() {
  useDocumentTitle('Admin Login');
  const { adminLogin, isAdmin } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ username: '', password: '' });
  const [error, setError] = useState('');
  const [pending, setPending] = useState(false);

  if (isAdmin) return <Navigate to={ROUTES.ADMIN_DASHBOARD} replace />;

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setPending(true);
    try {
      await adminLogin(form);
      navigate(location.state?.from ?? ROUTES.ADMIN_DASHBOARD, { replace: true });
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
        <h1 className={styles.title}>Admin Login</h1>
        <p className={styles.subtitle}>Sign in to manage members, payouts, products and orders.</p>
      </div>

      <form className={styles.form} onSubmit={handleSubmit} noValidate>
        <TextField
          label="Username"
          placeholder="Enter admin username"
          value={form.username}
          onChange={(e) => setForm((f) => ({ ...f, username: e.target.value }))}
          autoComplete="username"
          required
        />
        <TextField
          label="Password"
          type="password"
          placeholder="Enter your password"
          value={form.password}
          onChange={(e) => setForm((f) => ({ ...f, password: e.target.value }))}
          autoComplete="current-password"
          error={error}
          required
        />
        <Button
          type="submit"
          size="lg"
          icon={ShieldCheck}
          fullWidth
          loading={pending}
          disabled={!form.username || !form.password}
        >
          Login now
        </Button>
      </form>

      <p className={styles.alt}>
        Not an admin? <Link to={ROUTES.LOGIN}>Member login</Link>
      </p>

      <div className={styles.demo}>
        <strong>Demo admin login</strong>
        <br />
        Username: {DEMO_ADMIN.username} · Password: {DEMO_ADMIN.password}
        <br />
        <button
          type="button"
          onClick={() => setForm({ username: DEMO_ADMIN.username, password: DEMO_ADMIN.password })}
        >
          Fill demo credentials
        </button>
      </div>
    </>
  );
}
