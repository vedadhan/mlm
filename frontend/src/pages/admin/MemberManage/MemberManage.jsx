import { KeyRound, Save, ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import { useParams } from 'react-router';

import { CredentialFields, IssuedCredentials } from '@/components/admin/Credentials/Credentials';
import { MemberProfileFields } from '@/components/admin/MemberForm/MemberForm';
import { fromMemberForm, MEMBER_RULES, toMemberForm } from '@/components/admin/MemberForm/memberFields';
import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { CheckboxField, FormActions } from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import Modal from '@/components/common/Modal/Modal';
import { ROUTES } from '@/config/constants';
import { PERMISSIONS, RESTRICTIONS } from '@/config/permissions';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import adminService from '@/services/adminService';
import { formatDate } from '@/utils/format';
import { EMPTY_LOGIN, passwordError } from '@/utils/password';
import { validate } from '@/utils/validation';

import styles from './MemberManage.module.scss';

export default function MemberManage() {
  const { memberId } = useParams();
  const { data: member, loading, error, reload } = useApi(() => adminService.getMember(memberId), [memberId]);

  if (loading) return <Loader />;
  if (error) {
    return (
      <Card>
        <EmptyState
          title="Member not found"
          text={error.message}
          action={<Button to={ROUTES.ADMIN_MEMBERS}>Back to members</Button>}
        />
      </Card>
    );
  }
  // Keyed so the forms re-initialise from fresh data after each save
  return <ManageForms key={JSON.stringify(member)} member={member} onSaved={reload} />;
}

function ManageForms({ member, onSaved }) {
  const { can } = useAuth();
  return (
    <div className={styles.stack}>
      <Summary member={member} />
      <div className="grid-2">
        {can(PERMISSIONS.MEMBERS_CREDENTIALS) && <LoginCard member={member} onSaved={onSaved} />}
        {can(PERMISSIONS.MEMBERS_ACCESS) && <AccessCard member={member} onSaved={onSaved} />}
      </div>
      <ProfileCard member={member} onSaved={onSaved} />
    </div>
  );
}

function Summary({ member }) {
  const items = [
    ['Member ID', member.id],
    ['Sponsor', `${member.sponsorName ?? '—'} (${member.sponsorId})`],
    ['Placement', member.position === 'left' ? 'Left' : 'Right'],
    ['Joined', formatDate(member.joinedAt)],
    ['Activated', formatDate(member.activatedAt)],
  ];
  return (
    <Card
      title={member.name}
      subtitle={`${member.mobile} · ${member.email}`}
      actions={
        <div className="row-actions">
          <StatusBadge status={member.status} />
          {member.restrictions?.login && <Badge tone="danger">Login blocked</Badge>}
        </div>
      }
    >
      <dl className={styles.summary}>
        {items.map(([label, value]) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
    </Card>
  );
}

function LoginCard({ member, onSaved }) {
  const { run, pending } = useAsyncAction();
  const [login, setLogin] = useState(EMPTY_LOGIN);
  const [error, setError] = useState('');
  const [issued, setIssued] = useState(null);

  const handleSubmit = async (event) => {
    event.preventDefault();
    const invalid = login.password && passwordError(login.password);
    setError(invalid || '');
    if (invalid) return;
    const result = await run(
      () => adminService.resetPassword(member.id, login),
      member.hasLogin ? 'Password reset' : 'Login issued',
    );
    if (result) {
      setLogin(EMPTY_LOGIN);
      setIssued(result);
    }
  };

  const closeIssued = () => {
    setIssued(null);
    onSaved();
  };

  return (
    <Card
      title="Login credentials"
      subtitle="Username is the Member ID. Passwords can't be viewed — only reset."
    >
      <form className={styles.form} onSubmit={handleSubmit} noValidate>
        <p className={styles.status}>
          {member.hasLogin ? (
            <>
              <Badge tone="success">Login active</Badge> Issued {formatDate(member.loginIssuedAt)}
              {member.mustChangePassword && <Badge tone="warning">Temporary password</Badge>}
            </>
          ) : (
            <>
              <Badge tone="neutral">No login</Badge> This member cannot sign in until a login is issued.
            </>
          )}
        </p>
        <CredentialFields
          value={login}
          onChange={(next) => {
            setLogin(next);
            setError('');
          }}
          error={error}
        />
        <FormActions>
          <Button type="submit" icon={KeyRound} loading={pending}>
            {member.hasLogin ? 'Reset password' : 'Issue login'}
          </Button>
        </FormActions>
      </form>
      <Modal
        open={Boolean(issued)}
        title={member.hasLogin ? 'Password reset' : 'Login issued'}
        onClose={closeIssued}
        footer={<Button onClick={closeIssued}>Done</Button>}
      >
        {issued && <IssuedCredentials credentials={issued} name={member.name} />}
      </Modal>
    </Card>
  );
}

function AccessCard({ member, onSaved }) {
  const { run, pending } = useAsyncAction();
  const [restrictions, setRestrictions] = useState(member.restrictions);

  const save = async (event) => {
    event.preventDefault();
    if (await run(() => adminService.setRestrictions(member.id, restrictions), 'Access updated')) onSaved();
  };

  const toggleStatus = async () => {
    const next = member.status === 'active' ? 'inactive' : 'active';
    const ok = await run(
      () => adminService.setMemberStatus(member.id, next),
      next === 'active' ? 'Member ID activated' : 'Member ID deactivated',
    );
    if (ok) onSaved();
  };

  return (
    <Card title="Access control" subtitle="Restrictions apply immediately, even to a signed-in member.">
      <form className={styles.form} onSubmit={save} noValidate>
        {RESTRICTIONS.map((r) => (
          <div key={r.id}>
            <CheckboxField
              label={r.label}
              checked={Boolean(restrictions[r.id])}
              onChange={(e) => setRestrictions((s) => ({ ...s, [r.id]: e.target.checked }))}
            />
            <p className={styles.hint}>{r.hint}</p>
          </div>
        ))}
        <FormActions>
          <Button variant="outline" disabled={pending} onClick={toggleStatus}>
            {member.status === 'active' ? 'Deactivate ID' : 'Activate ID'}
          </Button>
          <Button type="submit" icon={ShieldCheck} loading={pending}>
            Save access
          </Button>
        </FormActions>
      </form>
    </Card>
  );
}

function ProfileCard({ member, onSaved }) {
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(() => toMemberForm(member));
  const [errors, setErrors] = useState({});

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, MEMBER_RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    if (await run(() => adminService.updateMember(member.id, fromMemberForm(form)), 'Profile saved'))
      onSaved();
  };

  return (
    <Card title="Edit member profile" subtitle="Bank details can only be changed here, by the admin.">
      <form onSubmit={handleSubmit} noValidate>
        <MemberProfileFields form={form} errors={errors} update={update} />
        <FormActions>
          <Button variant="ghost" to={ROUTES.ADMIN_MEMBERS}>
            Back to members
          </Button>
          <Button type="submit" icon={Save} loading={pending}>
            Save profile
          </Button>
        </FormActions>
      </form>
    </Card>
  );
}
