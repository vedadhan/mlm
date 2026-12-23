import { formatCurrency, formatIndianShort, initials, percent } from './format';

describe('formatIndianShort', () => {
  it('uses Lakh and Cr. like the business plan', () => {
    expect(formatIndianShort(450000)).toBe('4.5 Lakh');
    expect(formatIndianShort(10000000)).toBe('1 Cr.');
    expect(formatIndianShort(38500000)).toBe('3.85 Cr.');
  });

  it('keeps small numbers in Indian grouping', () => {
    expect(formatIndianShort(90000)).toBe('90,000');
  });
});

describe('format helpers', () => {
  it('formats rupees without decimals', () => {
    expect(formatCurrency(124850)).toBe('₹1,24,850');
  });

  it('builds initials from the first two words', () => {
    expect(initials('Arjun Kumar Mehta')).toBe('AK');
  });

  it('caps percent at 100 and handles a zero total', () => {
    expect(percent(150, 100)).toBe(100);
    expect(percent(5, 0)).toBe(0);
  });
});
