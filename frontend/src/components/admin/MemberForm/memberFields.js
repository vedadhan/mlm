import { ageFrom, isEmail, isIfsc, isMobile, isPan, isPincode } from '@/utils/validation';

export const NOMINEE_RELATIONS = [
  'Spouse',
  'Father',
  'Mother',
  'Son',
  'Daughter',
  'Brother',
  'Sister',
  'Other',
];

export const MEMBER_RULES = {
  name: (v) => (v.trim().length < 3 ? 'Enter the full name' : ''),
  mobile: (v) => (!isMobile(v) ? 'Enter a valid 10-digit mobile number' : ''),
  email: (v) => (!isEmail(v) ? 'Enter a valid email address' : ''),
  dob: (v) => (v && ageFrom(v) < 18 ? 'Member must be at least 18 years old' : ''),
  pincode: (v) => (v && !isPincode(v) ? 'Enter a valid 6-digit PIN code' : ''),
  ifsc: (v) => (v && !isIfsc(v) ? 'Enter a valid IFSC code' : ''),
  pan: (v) => (v && !isPan(v) ? 'Enter a valid PAN, e.g. ABCDE1234F' : ''),
};

export const toMemberForm = (m = {}) => ({
  name: m.name ?? '',
  mobile: m.mobile ?? '',
  email: m.email ?? '',
  dob: m.dob ?? '',
  gender: m.gender ?? '',
  address: m.address ?? '',
  city: m.city ?? '',
  state: m.state ?? '',
  pincode: m.pincode ?? '',
  pan: m.pan ?? '',
  accountName: m.bank?.accountName ?? '',
  accountNumber: m.bank?.accountNumber ?? '',
  ifsc: m.bank?.ifsc ?? '',
  bankName: m.bank?.bankName ?? '',
  branch: m.bank?.branch ?? '',
  nomineeName: m.nominee?.name ?? '',
  nomineeRelation: m.nominee?.relation ?? '',
});

// Form state → API payload ({ ...personal, bank, nominee })
export function fromMemberForm(form) {
  const { accountName, accountNumber, ifsc, bankName, branch, nomineeName, nomineeRelation, ...personal } =
    form;
  return {
    ...personal,
    name: personal.name.trim(),
    pan: personal.pan.trim().toUpperCase(),
    bank: { accountName, accountNumber, ifsc: ifsc.trim().toUpperCase(), bankName, branch },
    nominee: { name: nomineeName, relation: nomineeRelation },
  };
}
