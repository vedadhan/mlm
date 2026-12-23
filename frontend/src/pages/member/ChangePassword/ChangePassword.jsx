import { KeyRound } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import { FormActions, TextField } from '@/components/common/Form/Form';
import { ROUTES } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import { passwordError } from '@/utils/password';
import { validate } from '@/utils/validation';
import { useChangePasswordMutation } from '@/store/api';

import styles from './ChangePassword.module.scss';

const EMPTY = { currentPassword: '', newPassword: '', confirmPassword: '' };
const RULES = {
  currentPassword: (v) => (!v ? 'Enter your current password' : ''),
  newPassword: (v, all) =>
    passwordError(v) || (v === all.currentPassword ? 'Choose a different password' : ''),
  confirmPassword: (v, all) => (v !== all.newPassword ? 'Passwords do not match' : ''),
};

export default function ChangePassword() {
  const { user, mustChangePassword, refresh } = useAuth();
  const navigate = useNavigate();
  const { run, pending } = useAsyncAction();
  const [changePassword] = useChangePasswordMutation();
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    const ok = await run(
      () => changePassword({ memberId: user.id, ...form }).unwrap(),
      'Password updated successfully',
    );
    if (ok) {
      setForm(EMPTY);
      if (mustChangePassword) {
        // Clears the temporary-password flag in the session, which unlocks the rest of the panel
        await refresh();
        navigate(ROUTES.MEMBER_DASHBOARD, { replace: true });
      }
    }
  };

  return (
    <Card
      title="Change password"
      subtitle="Use a strong password you don't use anywhere else."
      className={styles.card}
    >
      {mustChangePassword && (
        <p className={styles.notice} role="status">
          Your password was set by the administrator. Choose a new password of your own to continue. Use the
          password you received as the current password.
        </p>
      )}
      <form onSubmit={handleSubmit} className={styles.form} noValidate>
        <TextField
          label="Current password"
          type="password"
          value={form.currentPassword}
          onChange={update('currentPassword')}
          error={errors.currentPassword}
          autoComplete="current-password"
          required
        />
        <TextField
          label="New password"
          type="password"
          value={form.newPassword}
          onChange={update('newPassword')}
          error={errors.newPassword}
          hint="Minimum 8 characters"
          autoComplete="new-password"
          required
        />
        <TextField
          label="Confirm new password"
          type="password"
          value={form.confirmPassword}
          onChange={update('confirmPassword')}
          error={errors.confirmPassword}
          autoComplete="new-password"
          required
        />
        <FormActions>
          <Button type="submit" icon={KeyRound} loading={pending}>
            Update password
          </Button>
        </FormActions>
      </form>
    </Card>
  );
}
