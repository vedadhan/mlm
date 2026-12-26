import { ArrowDownLeft, ArrowUpRight, ShoppingBag } from 'lucide-react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import StatCard from '@/components/common/StatCard/StatCard';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import usePlan from '@/hooks/usePlan';
import { formatCurrency, formatDate } from '@/utils/format';
import { queryState, useGetShoppingLedgerQuery, useGetShoppingSummaryQuery } from '@/store/api';

const COLUMNS = [
  { key: 'date', header: 'Date', value: (t) => formatDate(t.date) },
  {
    key: 'description',
    header: 'Details',
    render: (t) => <span className="cell-wrap">{t.description}</span>,
  },
  { key: 'ref', header: 'Reference' },
  { key: 'type', header: 'Type', render: (t) => <StatusBadge status={t.type} />, value: (t) => t.type },
  {
    key: 'amount',
    header: 'Amount',
    align: 'right',
    value: (t) => `${t.type === 'credit' ? '+' : '-'}${t.amount}`,
    render: (t) => (
      <span className={t.type === 'credit' ? 'amount-credit' : 'amount-debit'}>
        {t.type === 'credit' ? '+ ' : '− '}
        {formatCurrency(t.amount)}
      </span>
    ),
  },
  { key: 'balance', header: 'Balance', align: 'right', value: (t) => formatCurrency(t.balance) },
];

// Shopping → Shopping Wallet: a share of the team bonuses that can only pay for the member's own orders
export default function ShoppingWallet() {
  const { user } = useAuth();
  const plan = usePlan();
  const summary = queryState(useGetShoppingSummaryQuery(user.id));
  const ledger = queryState(useGetShoppingLedgerQuery(user.id));
  const s = summary.data;

  return (
    <>
      <PageHeader
        eyebrow="Shopping wallet balance"
        title={s ? formatCurrency(s.balance) : '…'}
        subtitle={
          plan.shoppingMaxOrderPercent >= 0
            ? `Pays up to ${plan.shoppingMaxOrderPercent}% of your own order. ${plan.shoppingIncomeSharePercent}% of your team bonuses is added here. It cannot be withdrawn.`
            : undefined
        }
        actions={
          <Button to={ROUTES.MEMBER_SHOP} variant="light" icon={ShoppingBag}>
            Order now
          </Button>
        }
      />

      <div className="grid-stats">
        <StatCard label="Total credited" value={s ? formatCurrency(s.credited) : '…'} icon={ArrowDownLeft} />
        <StatCard
          label="Total used"
          value={s ? formatCurrency(s.debited) : '…'}
          icon={ArrowUpRight}
          tone="red"
        />
      </div>

      <Card title="Shopping wallet statement">
        <DataTable
          columns={COLUMNS}
          rows={ledger.data}
          loading={ledger.loading}
          searchKeys={['description', 'ref']}
          exportName="shopping-wallet-statement"
          emptyTitle="No transactions yet"
          emptyText="A share of your leadership and repurchase bonuses appears here once it is paid."
        />
      </Card>
    </>
  );
}
