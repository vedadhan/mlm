import { useState } from 'react';
import { Link } from 'react-router';

import Button from '@/components/common/Button/Button';
import { TextField } from '@/components/common/Form/Form';
import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import { useForgotPasswordMutation } from '@/store/api';

import styles from '../auth.module.scss';

export default function ForgotPassword() {
  useDocumentTitle('Forgot Password');
  const [userId, setUserId] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [pending, setPending] = useState(false);
  const [forgotPassword] = useForgotPasswordMutation();

  const handleSubmit = async (event) => {
    event.preventDefault();
    setPending(true);
    setError('');
    try {
      const result = await forgotPassword({ userId }).unwrap();
      setMessage(result.message);
    } catch (err) {
      setError(err.message);
    } finally {
      setPending(false);
    }
  };

  return (
    <>
      <div className={styles.head}>
        <Logo size={56} className={styles.logo} />
        <h1 className={styles.title}>Forgot password?</h1>
        <p className={styles.subtitle}>
          Passwords are managed by the administrator. Enter your Member ID or registered email to request a
          new one.
        </p>
      </div>

      {message ? (
        <p className={styles.success} role="status">
          {message}
        </p>
      ) : (
        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          <TextField
            label="Member ID or Email"
            placeholder="e.g. AYU100245"
            value={userId}
            onChange={(e) => setUserId(e.target.value)}
            error={error}
            required
          />
          <Button type="submit" size="lg" fullWidth loading={pending} disabled={!userId}>
            Request new password
          </Button>
        </form>
      )}

      <p className={styles.alt}>
        Remembered it? <Link to={ROUTES.LOGIN}>Back to sign in</Link>
      </p>
    </>
  );
}
