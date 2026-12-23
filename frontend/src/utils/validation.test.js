import { ageFrom, isIfsc, isMobile, isPincode, validate } from './validation';

describe('validators', () => {
  it('accepts Indian mobile numbers only', () => {
    expect(isMobile('9876543210')).toBe(true);
    expect(isMobile('1234567890')).toBe(false);
    expect(isMobile('98765')).toBe(false);
  });

  it('checks PIN code and IFSC formats', () => {
    expect(isPincode('226001')).toBe(true);
    expect(isPincode('026001')).toBe(false);
    expect(isIfsc('hdfc0001234')).toBe(true);
    expect(isIfsc('HDFC1001234')).toBe(false);
  });

  it('computes age in whole years', () => {
    const tenYearsAgo = new Date();
    tenYearsAgo.setFullYear(tenYearsAgo.getFullYear() - 10);
    expect(ageFrom(tenYearsAgo.toISOString().slice(0, 10))).toBe(10);
  });
});

describe('validate', () => {
  it('returns only the failing fields and passes all values to each rule', () => {
    const errors = validate(
      { password: 'secret123', confirm: 'secret12', name: 'Arjun' },
      {
        name: (v) => (!v ? 'Required' : ''),
        confirm: (v, all) => (v !== all.password ? 'Passwords do not match' : ''),
      },
    );
    expect(errors).toEqual({ confirm: 'Passwords do not match' });
  });
});
