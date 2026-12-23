import { KeyRound } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import { FormActions, TextField } from '@/components/common/Form/Form';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import authService from '@/services/authService';
import { validate } from '@/utils/validation';

import styles from './ChangePassword.module.scss';

const EMPTY = { currentPassword: '', newPassword: '', confirmPassword: '' };
const RULES = {
  currentPassword: (v) => (!v ? 'Enter your current password' : ''),
  newPassword: (v, all) =>
    v.length < 8
      ? 'Use at least 8 characters'
      : v === all.currentPassword
        ? 'Choose a different password'
        : '',
  confirmPassword: (v, all) => (v !== all.newPassword ? 'Passwords do not match' : ''),
};

export default function ChangePassword() {
  const { user } = useAuth();
  const { run, pending } = useAsyncAction();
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
      () => authService.changePassword({ memberId: user.id, ...form }),
      'Password updated successfully',
    );
    if (ok) setForm(EMPTY);
  };

  return (
    <Card
      title="Change password"
      subtitle="Use a strong password you don't use anywhere else."
      className={styles.card}
    >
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
