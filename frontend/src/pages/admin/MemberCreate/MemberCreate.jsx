import { UserPlus } from 'lucide-react';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';

import { CredentialFields, IssuedCredentials } from '@/components/admin/Credentials/Credentials';
import { MemberProfileFields } from '@/components/admin/MemberForm/MemberForm';
import { fromMemberForm, MEMBER_RULES, toMemberForm } from '@/components/admin/MemberForm/memberFields';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import { FormActions, FormGrid, FormSection, SelectField, TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import { ROUTES, toPath } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import useMemberLookup from '@/hooks/useMemberLookup';
import { EMPTY_LOGIN, passwordError } from '@/utils/password';
import { validate } from '@/utils/validation';
import { useCreateMemberMutation } from '@/store/api';

const EMPTY = { sponsorId: '', position: '', ...toMemberForm() };
const RULES = {
  ...MEMBER_RULES,
  position: (v) => (!v ? 'Select a placement side' : ''),
};

// Admin → Add Member: creates the member, places them in the tree and issues their login in one step
export default function MemberCreate() {
  const navigate = useNavigate();
  const { run, pending } = useAsyncAction();
  const [createMember] = useCreateMemberMutation();
  // The genealogy tree's empty slots link here with ?sponsor=&position= prefilled
  const [params] = useSearchParams();
  const [form, setForm] = useState(() => ({
    ...EMPTY,
    sponsorId: params.get('sponsor') ?? '',
    position: ['left', 'right'].includes(params.get('position')) ? params.get('position') : '',
  }));
  const [login, setLogin] = useState(EMPTY_LOGIN);
  const [errors, setErrors] = useState({});
  const [created, setCreated] = useState(null);
  const sponsor = useMemberLookup(form.sponsorId);

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    if (sponsor.error) found.sponsorId = sponsor.error;
    if (login.password && passwordError(login.password)) found.password = passwordError(login.password);
    setErrors(found);
    if (Object.keys(found).length) return;

    const { sponsorId, position, ...profile } = form;
    const result = await run(
      () => createMember({ profile: { ...fromMemberForm(profile), sponsorId, position }, login }).unwrap(),
      'Member created and login issued',
    );
    if (result) setCreated(result);
  };

  const startOver = () => {
    setCreated(null);
    setForm(EMPTY);
    setLogin(EMPTY_LOGIN);
  };

  return (
    <Card
      title="Add member"
      subtitle="Create the member's account and login. Share the Member ID and password with them once saved."
    >
      <form onSubmit={handleSubmit} noValidate>
        <FormSection title="Sponsor & placement">
          <FormGrid columns={3}>
            <TextField
              label="Sponsor ID"
              placeholder="e.g. AYU100245"
              value={form.sponsorId}
              onChange={update('sponsorId')}
              error={errors.sponsorId || sponsor.error}
              hint={
                sponsor.name ? `Sponsor: ${sponsor.name}` : 'Leave blank to place directly under the company'
              }
            />
            <SelectField
              label="Placement side"
              placeholder="Select side"
              options={[
                { value: 'left', label: 'Left' },
                { value: 'right', label: 'Right' },
              ]}
              value={form.position}
              onChange={update('position')}
              error={errors.position}
              required
            />
          </FormGrid>
        </FormSection>

        <MemberProfileFields form={form} errors={errors} update={update} />

        <FormSection title="Login credentials">
          <p className="cell-sub">The Member ID is generated automatically and is the member's username.</p>
          <CredentialFields
            value={login}
            onChange={(next) => {
              setLogin(next);
              setErrors((er) => ({ ...er, password: undefined }));
            }}
            error={errors.password}
          />
        </FormSection>

        <FormActions>
          <Button variant="ghost" to={ROUTES.ADMIN_MEMBERS}>
            Cancel
          </Button>
          <Button type="submit" icon={UserPlus} loading={pending}>
            Create member
          </Button>
        </FormActions>
      </form>

      <Modal
        open={Boolean(created)}
        title="Member created"
        onClose={startOver}
        footer={
          <>
            <Button variant="ghost" onClick={startOver}>
              Add another
            </Button>
            <Button
              onClick={() => navigate(toPath(ROUTES.ADMIN_MEMBER_MANAGE, { memberId: created.member.id }))}
            >
              Manage member
            </Button>
          </>
        }
      >
        {created && <IssuedCredentials credentials={created.credentials} name={created.member.name} />}
      </Modal>
    </Card>
  );
}
