import cx from '@/utils/cx';

import styles from './Badge.module.scss';

// Status → [tone, label]. Status colors always come with a text label, never color alone.
const STATUS = {
  active: ['success', 'Active'],
  inactive: ['warning', 'Inactive'],
  blocked: ['danger', 'Blocked'],
  paid: ['success', 'Paid'],
  unpaid: ['warning', 'Unpaid'],
  approved: ['success', 'Approved'],
  partial: ['info', 'Partly approved'],
  pending: ['warning', 'Pending'],
  rejected: ['danger', 'Rejected'],
  not_uploaded: ['neutral', 'Not uploaded'],
  processing: ['info', 'Processing'],
  shipped: ['info', 'Shipped'],
  dispatched: ['info', 'Dispatched'],
  delivered: ['success', 'Delivered'],
  cancelled: ['danger', 'Cancelled'],
  open: ['warning', 'Open'],
  resolved: ['success', 'Resolved'],
  credit: ['success', 'Credit'],
  debit: ['danger', 'Debit'],
};

export default function Badge({ tone = 'neutral', children, className }) {
  return <span className={cx(styles.badge, styles[tone], className)}>{children}</span>;
}

export function StatusBadge({ status }) {
  const [tone, label] = STATUS[status] ?? ['neutral', status];
  return <Badge tone={tone}>{label}</Badge>;
}
