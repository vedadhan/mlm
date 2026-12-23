const inr = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 2 });
const inrCurrency = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
});
const dateFormat = new Intl.DateTimeFormat('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
const dateTimeFormat = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export const formatNumber = (value) => inr.format(Number(value) || 0);

export const formatCurrency = (value) => inrCurrency.format(Number(value) || 0);

// Compact Indian notation used throughout the business plan: 450000 => "4.5 Lakh", 10000000 => "1 Cr."
export function formatIndianShort(value) {
  const n = Number(value) || 0;
  const trim = (x) => Number(x.toFixed(2)).toString();
  if (n >= 1e7) return `${trim(n / 1e7)} Cr.`;
  if (n >= 1e5) return `${trim(n / 1e5)} Lakh`;
  return formatNumber(n);
}

export const formatDate = (value) => (value ? dateFormat.format(new Date(value)) : '—');

export const formatDateTime = (value) => (value ? dateTimeFormat.format(new Date(value)) : '—');

export const initials = (name = '') =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('');

export const percent = (part, total) => (total > 0 ? Math.min(100, Math.round((part / total) * 100)) : 0);
