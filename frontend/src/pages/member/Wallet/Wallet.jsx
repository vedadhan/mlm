import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight, Clock, Plus } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAuth from '@/hooks/useAuth';
import walletService from '@/services/walletService';
import { formatCurrency, formatDate } from '@/utils/format';

const COLUMNS = [
  { key: 'date', header: 'Date', value: (t) => formatDate(t.date) },
  {
    key: 'description',
    header: 'Description',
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

export default function Wallet() {
  const { user } = useAuth();
  const [type, setType] = useState('all');
  const summary = useApi(() => walletService.getSummary(user.id), [user.id]);
  const ledger = useApi(() => walletService.getLedger(user.id), [user.id]);

  const rows = ledger.data ?? [];
  const filtered = type === 'all' ? rows : rows.filter((t) => t.type === type);
  const s = summary.data;

  return (
    <>
      <PageHeader
        eyebrow="Available wallet balance"
        title={s ? formatCurrency(s.balance) : '…'}
        actions={
          <>
            <Button to={ROUTES.MEMBER_FUND_REQUEST} variant="light" icon={Plus}>
              Add funds
            </Button>
            <Button to={ROUTES.MEMBER_WITHDRAW} variant="light" icon={ArrowUpRight}>
              Withdraw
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
          label="Total debited"
          value={s ? formatCurrency(s.debited) : '…'}
          icon={ArrowUpRight}
          tone="red"
        />
        <StatCard
          label="Pending withdrawal"
          value={s ? formatCurrency(s.pendingWithdrawal) : '…'}
          icon={Clock}
          tone="gold"
          to={ROUTES.MEMBER_WITHDRAW}
        />
      </div>

      <Card title="Transaction history">
        <DataTable
          columns={COLUMNS}
          rows={filtered}
          loading={ledger.loading}
          searchKeys={['description', 'ref']}
          exportName="wallet-statement"
          emptyTitle="No transactions yet"
          toolbar={
            <Tabs
              value={type}
              onChange={setType}
              label="Transaction type"
              tabs={[
                { id: 'all', label: 'All' },
                { id: 'credit', label: 'Credits' },
                { id: 'debit', label: 'Debits' },
              ]}
            />
          }
        />
      </Card>
    </>
  );
}
