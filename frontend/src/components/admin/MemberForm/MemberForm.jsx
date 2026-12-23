import { FormGrid, FormSection, SelectField, TextAreaField, TextField } from '@/components/common/Form/Form';
import { INDIAN_STATES } from '@/utils/validation';

import { NOMINEE_RELATIONS } from './memberFields';

// Personal, address, bank and nominee sections. Admin-only: members cannot edit bank details themselves.
export function MemberProfileFields({ form, errors, update }) {
  return (
    <>
      <FormSection title="Personal details">
        <FormGrid columns={3}>
          <TextField
            label="Full name"
            value={form.name}
            onChange={update('name')}
            error={errors.name}
            autoComplete="off"
            required
          />
          <TextField
            label="Mobile number"
            prefix="+91"
            inputMode="numeric"
            maxLength={10}
            value={form.mobile}
            onChange={update('mobile')}
            error={errors.mobile}
            required
          />
          <TextField
            label="Email address"
            type="email"
            value={form.email}
            onChange={update('email')}
            error={errors.email}
            autoComplete="off"
            required
          />
          <TextField
            label="Date of birth"
            type="date"
            value={form.dob}
            onChange={update('dob')}
            error={errors.dob}
          />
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
            inputMode="numeric"
            maxLength={6}
            value={form.pincode}
            onChange={update('pincode')}
            error={errors.pincode}
          />
        </FormGrid>
      </FormSection>

      <FormSection title="Bank details (for incentive payout)">
        <FormGrid columns={3}>
          <TextField label="Account holder name" value={form.accountName} onChange={update('accountName')} />
          <TextField
            label="Account number"
            inputMode="numeric"
            value={form.accountNumber}
            onChange={update('accountNumber')}
          />
          <TextField label="IFSC code" value={form.ifsc} onChange={update('ifsc')} error={errors.ifsc} />
          <TextField label="Bank name" value={form.bankName} onChange={update('bankName')} />
          <TextField label="Branch" value={form.branch} onChange={update('branch')} />
          <TextField
            label="PAN"
            maxLength={10}
            value={form.pan}
            onChange={update('pan')}
            error={errors.pan}
          />
        </FormGrid>
      </FormSection>

      <FormSection title="Nominee">
        <FormGrid columns={3}>
          <TextField label="Nominee name" value={form.nomineeName} onChange={update('nomineeName')} />
          <SelectField
            label="Relation"
            placeholder="Select relation"
            options={NOMINEE_RELATIONS}
            value={form.nomineeRelation}
            onChange={update('nomineeRelation')}
          />
        </FormGrid>
      </FormSection>
    </>
  );
}
