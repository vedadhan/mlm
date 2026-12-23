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
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import {
  queryState,
  useGetMemberQuery,
  useResetPasswordMutation,
  useSetMemberStatusMutation,
  useSetRestrictionsMutation,
  useUpdateMemberMutation,
} from '@/store/api';
import { formatDate } from '@/utils/format';
import { EMPTY_LOGIN, passwordError } from '@/utils/password';
import { validate } from '@/utils/validation';

import styles from './MemberManage.module.scss';

export default function MemberManage() {
  const { memberId } = useParams();
  const { data: member, loading, error } = queryState(useGetMemberQuery(memberId));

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
  // Saves invalidate the member in the store, so `member` refreshes by itself. The forms are keyed by ID
  // only: they keep what the admin just entered, and the one-time password dialog survives the refetch.
  return <ManageForms key={member.id} member={member} />;
}

function ManageForms({ member }) {
  const { can } = useAuth();
  return (
    <div className={styles.stack}>
      <Summary member={member} />
      <div className="grid-2">
        {can(PERMISSIONS.MEMBERS_CREDENTIALS) && <LoginCard member={member} />}
        {can(PERMISSIONS.MEMBERS_ACCESS) && <AccessCard member={member} />}
      </div>
      <ProfileCard member={member} />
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

function LoginCard({ member }) {
  const { run, pending } = useAsyncAction();
  const [resetPassword] = useResetPasswordMutation();
  const [login, setLogin] = useState(EMPTY_LOGIN);
  const [error, setError] = useState('');
  const [issued, setIssued] = useState(null);

  const handleSubmit = async (event) => {
    event.preventDefault();
    const invalid = login.password && passwordError(login.password);
    setError(invalid || '');
    if (invalid) return;
    const result = await run(
      () => resetPassword({ id: member.id, login }).unwrap(),
      member.hasLogin ? 'Password reset' : 'Login issued',
    );
    if (result) {
      setLogin(EMPTY_LOGIN);
      setIssued(result);
    }
  };

  const closeIssued = () => setIssued(null);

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

function AccessCard({ member }) {
  const { run, pending } = useAsyncAction();
  const [saveRestrictions] = useSetRestrictionsMutation();
  const [setMemberStatus] = useSetMemberStatusMutation();
  const [restrictions, setRestrictions] = useState(member.restrictions);

  const save = async (event) => {
    event.preventDefault();
    await run(() => saveRestrictions({ id: member.id, restrictions }).unwrap(), 'Access updated');
  };

  const toggleStatus = async () => {
    const next = member.status === 'active' ? 'inactive' : 'active';
    await run(
      () => setMemberStatus({ id: member.id, status: next }).unwrap(),
      next === 'active' ? 'Member ID activated' : 'Member ID deactivated',
    );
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

function ProfileCard({ member }) {
  const { run, pending } = useAsyncAction();
  const [updateMember] = useUpdateMemberMutation();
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
    await run(() => updateMember({ id: member.id, changes: fromMemberForm(form) }).unwrap(), 'Profile saved');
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
