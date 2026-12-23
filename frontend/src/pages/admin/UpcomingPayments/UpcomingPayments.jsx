import { CalendarClock, HandCoins, Users } from 'lucide-react';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import StatCard from '@/components/common/StatCard/StatCard';
import { ROUTES } from '@/config/constants';
import { formatCurrency } from '@/utils/format';
import { queryState, useGetUpcomingPaymentsQuery } from '@/store/api';

const COLUMNS = [
  {
    key: 'member',
    header: 'Member',
    render: (r) => (
      <>
        <span className="cell-strong">{r.memberName}</span>
        <span className="cell-sub">
          {r.id} · {r.mobile}
        </span>
      </>
    ),
    value: (r) => `${r.memberName} (${r.id})`,
  },
  { key: 'bank', header: 'Bank account', value: (r) => r.bank ?? 'Not added' },
  {
    key: 'unpaidIncome',
    header: 'Income to credit',
    align: 'right',
    render: (r) => (
      <>
        {formatCurrency(r.unpaidIncome)}
        {r.incomeCount > 0 && <span className="cell-sub">{r.incomeCount} entries</span>}
      </>
    ),
    value: (r) => r.unpaidIncome,
  },
  {
    key: 'pendingWithdrawal',
    header: 'Withdrawal to pay',
    align: 'right',
    value: (r) => formatCurrency(r.pendingWithdrawal),
  },
  {
    key: 'total',
    header: 'Total',
    align: 'right',
    render: (r) => <strong>{formatCurrency(r.total)}</strong>,
    value: (r) => r.total,
  },
  {
    key: 'hold',
    header: 'Status',
    render: (r) => <Badge tone={r.onHold ? 'danger' : 'success'}>{r.onHold ? 'On hold' : 'Ready'}</Badge>,
    value: (r) => (r.onHold ? 'On hold' : 'Ready'),
  },
];

// Payment → Upcoming Payment View: what goes out at the next payout, member by member
export default function UpcomingPayments() {
  const { data, loading } = queryState(useGetUpcomingPaymentsQuery());
  const rows = data ?? [];
  const total = (key) => rows.reduce((t, r) => t + r[key], 0);

  return (
    <>
      <div className="grid-stats">
        <StatCard
          label="Income to credit"
          value={formatCurrency(total('unpaidIncome'))}
          icon={CalendarClock}
          to={ROUTES.ADMIN_PAYOUTS}
        />
        <StatCard
          label="Withdrawals to pay"
          value={formatCurrency(total('pendingWithdrawal'))}
          icon={HandCoins}
          tone="gold"
          to={ROUTES.ADMIN_WITHDRAWALS}
        />
        <StatCard label="Members" value={rows.length} icon={Users} tone="blue" />
      </div>
      <Card
        title="Upcoming payments"
        subtitle="Unpaid incomes are credited to wallets from Make Payment; withdrawals are paid from Withdrawal Requests. Members with a payout or withdrawal block are on hold."
        actions={
          <div className="row-actions">
            <Button size="sm" variant="outline" to={ROUTES.ADMIN_WITHDRAWALS}>
              Withdrawals
            </Button>
            <Button size="sm" to={ROUTES.ADMIN_PAYOUTS}>
              Make payment
            </Button>
          </div>
        }
      >
        <DataTable
          columns={COLUMNS}
          rows={rows}
          loading={loading}
          searchKeys={['id', 'memberName', 'mobile']}
          exportName="upcoming-payments"
          emptyTitle="Nothing due"
          emptyText="No unpaid incomes or pending withdrawals."
        />
      </Card>
    </>
  );
}
