import { CircleCheck, Gift } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';

import Button from '@/components/common/Button/Button';
import { CheckboxField, FormGrid, FormSection, SelectField, TextField } from '@/components/common/Form/Form';
import Logo from '@/components/common/Logo/Logo';
import Modal from '@/components/common/Modal/Modal';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import useMemberLookup from '@/hooks/useMemberLookup';
import { KYC_DOCUMENTS } from '@/mocks/company';
import { ageFrom, INDIAN_STATES, isEmail, isMobile, isPincode, validate } from '@/utils/validation';

import styles from './Register.module.scss';

const RULES = {
  name: (v) => (v.trim().length < 3 ? 'Enter your full name' : ''),
  mobile: (v) => (!isMobile(v) ? 'Enter a valid 10-digit mobile number' : ''),
  email: (v) => (!isEmail(v) ? 'Enter a valid email address' : ''),
  dob: (v) => (!v ? 'Select your date of birth' : ageFrom(v) < 18 ? 'You must be at least 18 years old' : ''),
  gender: (v) => (!v ? 'Select gender' : ''),
  position: (v) => (!v ? 'Select a placement side' : ''),
  password: (v) => (v.length < 8 ? 'Password must be at least 8 characters' : ''),
  confirmPassword: (v, all) => (v !== all.password ? 'Passwords do not match' : ''),
  pincode: (v) => (!isPincode(v) ? 'Enter a valid 6-digit PIN code' : ''),
  city: (v) => (!v.trim() ? 'Enter your city' : ''),
  state: (v) => (!v ? 'Select your state' : ''),
  agree: (v) => (!v ? 'Please accept the terms to continue' : ''),
};

export default function Register() {
  useDocumentTitle('Join Ayuvexa');
  const { register, isMember } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [form, setForm] = useState({
    name: '',
    mobile: '',
    email: '',
    dob: '',
    gender: '',
    sponsorId: params.get('sponsor') ?? '',
    position: params.get('position') ?? '',
    password: '',
    confirmPassword: '',
    pincode: '',
    city: '',
    state: '',
    agree: false,
  });
  const [errors, setErrors] = useState({});
  const [pending, setPending] = useState(false);
  const [created, setCreated] = useState(null);

  // Look up the sponsor as the ID is typed so the member can confirm who referred them
  const sponsor = useMemberLookup(form.sponsorId);

  const update = (field) => (event) => {
    const value = event.target.type === 'checkbox' ? event.target.checked : event.target.value;
    setForm((f) => ({ ...f, [field]: value }));
    setErrors((e) => ({ ...e, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    if (sponsor.error) found.sponsorId = sponsor.error;
    setErrors(found);
    if (Object.keys(found).length) return;

    setPending(true);
    try {
      const result = await register(form, { signIn: !isMember });
      // Remember who registered: the session changes after a visitor signs up
      setCreated({ ...result, onBehalf: isMember });
    } catch (err) {
      setErrors({ sponsorId: err.message });
    } finally {
      setPending(false);
    }
  };

  const onBehalf = Boolean(created?.onBehalf);
  const nextRoute = onBehalf ? ROUTES.MEMBER_GENEALOGY : ROUTES.MEMBER_DASHBOARD;
  const firstName = form.name.split(' ')[0];

  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <Link to={ROUTES.HOME} aria-label="Back to home">
          <Logo size={52} />
        </Link>
        <span className={styles.already}>
          Already registered? <Link to={ROUTES.LOGIN}>Sign in</Link>
        </span>
      </header>

      <div className={styles.intro}>
        <span className={styles.free}>
          <Gift size={16} aria-hidden="true" /> Free registration
        </span>
        <h1>Create your Ayuvexa account</h1>
        <p>Register as a member to get started. Complete your details below.</p>
      </div>

      <form className={styles.card} onSubmit={handleSubmit} noValidate>
        <FormSection title="Sponsor & placement">
          <FormGrid columns={3}>
            <TextField
              label="Sponsor / Referral ID"
              placeholder="e.g. AYU100245 (optional)"
              value={form.sponsorId}
              onChange={update('sponsorId')}
              error={errors.sponsorId || sponsor.error}
              hint={sponsor.name ? `Sponsor: ${sponsor.name}` : 'Leave blank to join under the company'}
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

        <FormSection title="Personal information">
          <FormGrid columns={3}>
            <TextField
              label="Full name"
              placeholder="Enter your full name"
              value={form.name}
              onChange={update('name')}
              error={errors.name}
              autoComplete="name"
              required
            />
            <TextField
              label="Mobile number"
              placeholder="10-digit mobile number"
              inputMode="numeric"
              maxLength={10}
              prefix="+91"
              value={form.mobile}
              onChange={update('mobile')}
              error={errors.mobile}
              autoComplete="tel-national"
              required
            />
            <TextField
              label="Email address"
              type="email"
              placeholder="name@example.com"
              value={form.email}
              onChange={update('email')}
              error={errors.email}
              autoComplete="email"
              required
            />
            <TextField
              label="Date of birth"
              type="date"
              value={form.dob}
              onChange={update('dob')}
              error={errors.dob}
              required
            />
            <SelectField
              label="Gender"
              placeholder="Select gender"
              options={['Male', 'Female', 'Other']}
              value={form.gender}
              onChange={update('gender')}
              error={errors.gender}
              required
            />
          </FormGrid>
        </FormSection>

        <FormSection title="Login credentials">
          <FormGrid columns={2}>
            <TextField
              label="Create password"
              type="password"
              placeholder="Minimum 8 characters"
              value={form.password}
              onChange={update('password')}
              error={errors.password}
              autoComplete="new-password"
              required
            />
            <TextField
              label="Confirm password"
              type="password"
              placeholder="Re-enter your password"
              value={form.confirmPassword}
              onChange={update('confirmPassword')}
              error={errors.confirmPassword}
              autoComplete="new-password"
              required
            />
          </FormGrid>
        </FormSection>

        <FormSection title="Address">
          <FormGrid columns={3}>
            <TextField
              label="PIN code"
              placeholder="Enter PIN code"
              inputMode="numeric"
              maxLength={6}
              value={form.pincode}
              onChange={update('pincode')}
              error={errors.pincode}
              autoComplete="postal-code"
              required
            />
            <TextField
              label="City"
              placeholder="Enter city"
              value={form.city}
              onChange={update('city')}
              error={errors.city}
              autoComplete="address-level2"
              required
            />
            <SelectField
              label="State"
              placeholder="Select state"
              options={INDIAN_STATES}
              value={form.state}
              onChange={update('state')}
              error={errors.state}
              required
            />
          </FormGrid>
        </FormSection>

        <div className={styles.footer}>
          <div>
            <CheckboxField
              label="I agree to the Terms & Conditions and Privacy Policy of Ayuvexa Lifecare Pvt. Ltd."
              checked={form.agree}
              onChange={update('agree')}
            />
            {errors.agree && <p className={styles.error}>{errors.agree}</p>}
          </div>
          <Button type="submit" size="lg" loading={pending}>
            Create account
          </Button>
        </div>
      </form>

      <Modal
        open={Boolean(created)}
        title="Registration successful"
        onClose={() => navigate(nextRoute, { replace: true })}
        footer={
          <Button onClick={() => navigate(nextRoute, { replace: true })}>
            {onBehalf ? 'Back to genealogy' : 'Go to dashboard'}
          </Button>
        }
      >
        <div className={styles.success}>
          <CircleCheck size={48} aria-hidden="true" />
          <p>
            {onBehalf
              ? `${firstName} has been added to your team.`
              : `Welcome to the Ayuvexa family, ${firstName}!`}
          </p>
          <p className={styles.memberId}>
            Member ID: <strong>{created?.memberId}</strong>
          </p>
          <p className={styles.note}>
            Save this ID — it is used to sign in. Complete your KYC (
            {KYC_DOCUMENTS.map((d) => d.name).join(', ')}) to start receiving incentives.
          </p>
        </div>
      </Modal>
    </div>
  );
}
