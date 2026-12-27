import { CircleCheck, Gift } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';

import BotTrap from '@/components/common/BotTrap/BotTrap';
import Button from '@/components/common/Button/Button';
import { CheckboxField, FormGrid, FormSection, SelectField, TextField } from '@/components/common/Form/Form';
import Logo from '@/components/common/Logo/Logo';
import Modal from '@/components/common/Modal/Modal';
import { ROUTES } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useAuth from '@/hooks/useAuth';
import useBotTrap, { BOT_MESSAGE } from '@/hooks/useBotTrap';
import useSeo from '@/hooks/useSeo';
import useMemberLookup from '@/hooks/useMemberLookup';
import { ageFrom, INDIAN_STATES, isEmail, isMobile, isPincode, validate } from '@/utils/validation';
import { useSubmitJoinRequestMutation } from '@/store/api';

import styles from './Register.module.scss';

const RULES = {
  joinBy: (v) => (!v ? 'Select Yes or No' : ''),
  name: (v) => (v.trim().length < 3 ? 'Enter your full name' : ''),
  mobile: (v) => (!isMobile(v) ? 'Enter a valid 10-digit mobile number' : ''),
  email: (v) => (!isEmail(v) ? 'Enter a valid email address' : ''),
  dob: (v) => (!v ? 'Select your date of birth' : ageFrom(v) < 18 ? 'You must be at least 18 years old' : ''),
  gender: (v) => (!v ? 'Select gender' : ''),
  position: (v) => (!v ? 'Select a placement side' : ''),
  pincode: (v) => (!isPincode(v) ? 'Enter a valid 6-digit PIN code' : ''),
  city: (v) => (!v.trim() ? 'Enter your city' : ''),
  state: (v) => (!v ? 'Select your state' : ''),
  agree: (v) => (!v ? 'Please accept the terms to continue' : ''),
};

// Public join form. It creates a join request, not a login: the admin verifies the applicant and issues
// the Member ID and password (Admin → Join Requests). Members use it to refer someone into their downline.
export default function Register() {
  useSeo(SEO_PAGES[ROUTES.REGISTER]);
  const { isMember } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [form, setForm] = useState({
    name: '',
    mobile: '',
    email: '',
    dob: '',
    gender: '',
    // Referral links carry ?sponsor=, so they open with the sponsor already chosen
    joinBy: params.get('sponsor') ? 'yes' : '',
    sponsorId: params.get('sponsor') ?? '',
    position: params.get('position') ?? '',
    pincode: '',
    city: '',
    state: '',
    agree: false,
  });
  const [errors, setErrors] = useState({});
  const [pending, setPending] = useState(false);
  const [submitJoinRequest] = useSubmitJoinRequestMutation();
  const [created, setCreated] = useState(null);
  const { trapRef, isBot } = useBotTrap();

  // Look up the sponsor as the ID is typed so the member can confirm who referred them
  const hasSponsor = form.joinBy === 'yes';
  const sponsor = useMemberLookup(hasSponsor ? form.sponsorId : '');

  const update = (field) => (event) => {
    const value = event.target.type === 'checkbox' ? event.target.checked : event.target.value;
    setForm((f) => ({ ...f, [field]: value }));
    setErrors((e) => ({ ...e, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    if (hasSponsor && !form.sponsorId.trim()) found.sponsorId = 'Enter the Sponsor / Referral ID';
    else if (sponsor.error) found.sponsorId = sponsor.error;
    setErrors(found);
    if (Object.keys(found).length) return;
    if (isBot()) {
      setErrors({ agree: BOT_MESSAGE });
      return;
    }

    setPending(true);
    try {
      const request = await submitJoinRequest({
        ...form,
        sponsorId: hasSponsor ? form.sponsorId : '',
      }).unwrap();
      setCreated({ ...request, onBehalf: isMember });
    } catch (err) {
      setErrors(/sponsor/i.test(err.message) ? { sponsorId: err.message } : { email: err.message });
    } finally {
      setPending(false);
    }
  };

  const onBehalf = Boolean(created?.onBehalf);
  const nextRoute = onBehalf ? ROUTES.MEMBER_GENEALOGY : ROUTES.HOME;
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
        <h1>Join Ayuvexa</h1>
        <p>
          Submit your details below. Once verified, the Ayuvexa team will create your account and share your
          Member ID and password.
        </p>
      </div>

      <form className={styles.card} onSubmit={handleSubmit} noValidate>
        <BotTrap ref={trapRef} />
        <FormSection title="Sponsor & placement">
          <FormGrid columns={3}>
            <SelectField
              label="Join by sponsor / referral"
              placeholder="Select Yes or No"
              options={[
                { value: 'yes', label: 'Yes' },
                { value: 'no', label: 'No' },
              ]}
              value={form.joinBy}
              onChange={update('joinBy')}
              error={errors.joinBy}
              hint={form.joinBy === 'no' ? 'You will join directly under the company' : undefined}
              required
            />
            {hasSponsor && (
              <>
                <TextField
                  label="Sponsor / Referral ID"
                  placeholder="e.g. AYU100245"
                  value={form.sponsorId}
                  onChange={update('sponsorId')}
                  error={errors.sponsorId || sponsor.error}
                  required
                />
                <TextField
                  label="Sponsor name"
                  placeholder="Filled in from the ID"
                  value={sponsor.name}
                  readOnly
                />
              </>
            )}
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
            Submit request
          </Button>
        </div>
      </form>

      <Modal
        open={Boolean(created)}
        title="Request submitted"
        onClose={() => navigate(nextRoute, { replace: true })}
        footer={
          <Button onClick={() => navigate(nextRoute, { replace: true })}>
            {onBehalf ? 'Back to genealogy' : 'Back to home'}
          </Button>
        }
      >
        <div className={styles.success}>
          <CircleCheck size={48} aria-hidden="true" />
          <p>
            {onBehalf
              ? `${firstName}'s request to join your team has been sent to the admin.`
              : `Thank you, ${firstName}! Your request has been received.`}
          </p>
          <p className={styles.memberId}>
            Reference: <strong>{created?.id}</strong>
          </p>
          <p className={styles.note}>
            After verification, the Member ID and password will be shared on the registered mobile number and
            email. Use them to sign in, then set your own password.
          </p>
        </div>
      </Modal>
    </div>
  );
}
