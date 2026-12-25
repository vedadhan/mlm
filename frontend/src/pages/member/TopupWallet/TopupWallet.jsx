import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight, Clock, Plus, Zap } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import { formatCurrency, formatDate } from '@/utils/format';
import { queryState, useGetTopupLedgerQuery, useGetTopupSummaryQuery } from '@/store/api';

const SOURCES = [
  { id: 'all', label: 'All' },
  { id: 'fund-request', label: 'Top-ups' },
  { id: 'conversion', label: 'From income' },
  { id: 'transfer', label: 'Transfers' },
  { id: 'activation', label: 'Activations' },
];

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

// Activation → Top-up Wallet: the wallet that pays for ID activations (the demo's "Pin balance")
export default function TopupWallet() {
  const { user } = useAuth();
  const [source, setSource] = useState('all');
  const summary = queryState(useGetTopupSummaryQuery(user.id));
  const ledger = queryState(useGetTopupLedgerQuery(user.id));

  const rows = ledger.data ?? [];
  const filtered = source === 'all' ? rows : rows.filter((t) => t.source === source);
  const s = summary.data;

  return (
    <>
      <PageHeader
        eyebrow="Top-up wallet balance"
        title={s ? formatCurrency(s.balance) : '…'}
        subtitle="Used to activate IDs. Add funds with a top-up request or move money from your income wallet."
        actions={
          <>
            <Button to={ROUTES.MEMBER_ACTIVATE} variant="light" icon={Zap}>
              Activate ID
            </Button>
            <Button to={ROUTES.MEMBER_FUND_REQUEST} variant="light" icon={Plus}>
              Add funds
            </Button>
            <Button to={ROUTES.MEMBER_FUND_TRANSFER} variant="light" icon={ArrowLeftRight}>
              Transfer
            </Button>
          </>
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
        <StatCard
          label="Requests awaiting approval"
          value={s ? formatCurrency(s.pendingRequests) : '…'}
          icon={Clock}
          tone="gold"
          to={ROUTES.MEMBER_FUND_REQUEST}
        />
      </div>

      <Card title="Top-up wallet statement">
        <DataTable
          columns={COLUMNS}
          rows={filtered}
          loading={ledger.loading}
          searchKeys={['description', 'ref']}
          exportName="topup-wallet-statement"
          emptyTitle="No transactions yet"
          emptyText="Approved top-up requests and activations appear here."
          toolbar={<Tabs value={source} onChange={setSource} label="Transaction source" tabs={SOURCES} />}
        />
      </Card>
    </>
  );
}
