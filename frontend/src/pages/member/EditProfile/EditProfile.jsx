import { useState } from 'react';
import { useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import {
  FormActions,
  FormGrid,
  FormSection,
  SelectField,
  TextAreaField,
  TextField,
} from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import memberService from '@/services/memberService';
import { INDIAN_STATES, isEmail, isIfsc, isMobile, isPincode, validate } from '@/utils/validation';

const RULES = {
  name: (v) => (v.trim().length < 3 ? 'Enter your full name' : ''),
  email: (v) => (!isEmail(v) ? 'Enter a valid email' : ''),
  mobile: (v) => (!isMobile(v) ? 'Enter a valid mobile number' : ''),
  pincode: (v) => (v && !isPincode(v) ? 'Enter a valid PIN code' : ''),
  ifsc: (v) => (v && !isIfsc(v) ? 'Enter a valid IFSC code' : ''),
};

const toForm = (m) => ({
  name: m.name ?? '',
  email: m.email ?? '',
  mobile: m.mobile ?? '',
  dob: m.dob ?? '',
  gender: m.gender ?? '',
  address: m.address ?? '',
  city: m.city ?? '',
  state: m.state ?? '',
  pincode: m.pincode ?? '',
  accountName: m.bank?.accountName ?? '',
  accountNumber: m.bank?.accountNumber ?? '',
  ifsc: m.bank?.ifsc ?? '',
  bankName: m.bank?.bankName ?? '',
  branch: m.bank?.branch ?? '',
  nomineeName: m.nominee?.name ?? '',
  nomineeRelation: m.nominee?.relation ?? '',
});

export default function EditProfile() {
  const { user } = useAuth();
  const { data: member, loading } = useApi(() => memberService.getProfile(user.id), [user.id]);

  if (loading) return <Loader />;
  return <ProfileForm member={member} />;
}

// Mounted once the profile has loaded, so the form state initializes straight from it
function ProfileForm({ member }) {
  const { user, updateUser } = useAuth();
  const navigate = useNavigate();
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(() => toForm(member));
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

    const { accountName, accountNumber, ifsc, bankName, branch, nomineeName, nomineeRelation, ...personal } =
      form;
    const saved = await run(
      () =>
        memberService.updateProfile(user.id, {
          ...personal,
          bank: { accountName, accountNumber, ifsc: ifsc.toUpperCase(), bankName, branch },
          nominee: { name: nomineeName, relation: nomineeRelation },
        }),
      'Profile updated successfully',
    );
    if (saved) {
      updateUser({ name: saved.name, email: saved.email });
      navigate(ROUTES.MEMBER_PROFILE);
    }
  };

  return (
    <Card title="Edit profile" subtitle="Keep your member information up to date.">
      <form onSubmit={handleSubmit} noValidate>
        <FormSection title="Personal details">
          <FormGrid columns={3}>
            <TextField label="Member ID" value={member.id} readOnly />
            <TextField
              label="Full name"
              value={form.name}
              onChange={update('name')}
              error={errors.name}
              required
            />
            <TextField
              label="Email address"
              type="email"
              value={form.email}
              onChange={update('email')}
              error={errors.email}
              required
            />
            <TextField
              label="Mobile number"
              prefix="+91"
              maxLength={10}
              value={form.mobile}
              onChange={update('mobile')}
              error={errors.mobile}
              required
            />
            <TextField label="Date of birth" type="date" value={form.dob} onChange={update('dob')} />
            <SelectField
              label="Gender"
              placeholder="Select gender"
              options={['Male', 'Female', 'Other']}
              value={form.gender}
              onChange={update('gender')}
            />
          </FormGrid>
        </FormSection>

        <FormSection title="Address">
          <TextAreaField label="Street address" rows={2} value={form.address} onChange={update('address')} />
          <FormGrid columns={3}>
            <TextField label="City" value={form.city} onChange={update('city')} />
            <SelectField
              label="State"
              placeholder="Select state"
              options={INDIAN_STATES}
              value={form.state}
              onChange={update('state')}
            />
            <TextField
              label="PIN code"
              maxLength={6}
              value={form.pincode}
              onChange={update('pincode')}
              error={errors.pincode}
            />
          </FormGrid>
        </FormSection>

        <FormSection title="Bank details (for incentive payout)">
          <FormGrid columns={3}>
            <TextField
              label="Account holder name"
              value={form.accountName}
              onChange={update('accountName')}
            />
            <TextField
              label="Account number"
              inputMode="numeric"
              value={form.accountNumber}
              onChange={update('accountNumber')}
            />
            <TextField label="IFSC code" value={form.ifsc} onChange={update('ifsc')} error={errors.ifsc} />
            <TextField label="Bank name" value={form.bankName} onChange={update('bankName')} />
            <TextField label="Branch" value={form.branch} onChange={update('branch')} />
          </FormGrid>
        </FormSection>

        <FormSection title="Nominee">
          <FormGrid columns={3}>
            <TextField label="Nominee name" value={form.nomineeName} onChange={update('nomineeName')} />
            <SelectField
              label="Relation"
              placeholder="Select relation"
              options={['Spouse', 'Father', 'Mother', 'Son', 'Daughter', 'Brother', 'Sister', 'Other']}
              value={form.nomineeRelation}
              onChange={update('nomineeRelation')}
            />
          </FormGrid>
        </FormSection>

        <FormActions>
          <Button variant="ghost" to={ROUTES.MEMBER_PROFILE}>
            Cancel
          </Button>
          <Button type="submit" loading={pending}>
            Save changes
          </Button>
        </FormActions>
      </form>
    </Card>
  );
}
