import { ArrowDownLeft, ArrowUpRight } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { SelectField } from '@/components/common/Form/Form';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import { formatCurrency, formatDateTime } from '@/utils/format';
import { queryState, useGetTransactionsQuery } from '@/store/api';

import styles from './Transactions.module.scss';

const COLUMNS = [
  { key: 'ref', header: 'Ref' },
  { key: 'date', header: 'Date', value: (t) => formatDateTime(t.date) },
  {
    key: 'member',
    header: 'Member',
    render: (t) => (
      <>
        <span className="cell-strong">{t.memberName}</span>
        <span className="cell-sub">{t.memberId}</span>
      </>
    ),
    value: (t) => `${t.memberName} (${t.memberId})`,
  },
  { key: 'category', header: 'Category' },
  {
    key: 'description',
    header: 'Details',
    render: (t) => <span className="cell-wrap">{t.description}</span>,
  },
  { key: 'type', header: 'Type', render: (t) => <StatusBadge status={t.type} />, value: (t) => t.type },
  {
    key: 'amount',
    header: 'Amount',
    align: 'right',
    render: (t) => (
      <span className={t.type === 'credit' ? 'amount-credit' : 'amount-debit'}>
        {t.type === 'credit' ? '+' : '−'}
        {formatCurrency(t.amount)}
      </span>
    ),
    value: (t) => (t.type === 'credit' ? t.amount : -t.amount),
  },
];

// Payment → All Transaction: every wallet credit and debit across the company
export default function Transactions() {
  const { data, loading } = queryState(useGetTransactionsQuery());
  const [type, setType] = useState('all');
  const [category, setCategory] = useState('');
  const rows = (data ?? []).filter(
    (t) => (type === 'all' || t.type === type) && (!category || t.category === category),
  );
  const total = (kind) => rows.filter((t) => t.type === kind).reduce((s, t) => s + t.amount, 0);
  const categories = [...new Set((data ?? []).map((t) => t.category))].sort();

  return (
    <>
      <div className="grid-stats">
        <StatCard label="Credits" value={formatCurrency(total('credit'))} icon={ArrowDownLeft} />
        <StatCard label="Debits" value={formatCurrency(total('debit'))} icon={ArrowUpRight} tone="red" />
      </div>
      <Card
        title="All transactions"
        subtitle="Incomes, fund additions, withdrawals, transfers, purchases and activations."
      >
        <DataTable
          columns={COLUMNS}
          rows={rows}
          loading={loading}
          searchKeys={['ref', 'memberId', 'memberName', 'description']}
          exportName="transactions"
          toolbar={
            <>
              <Tabs
                value={type}
                onChange={setType}
                label="Type"
                tabs={[
                  { id: 'all', label: 'All' },
                  { id: 'credit', label: 'Credit' },
                  { id: 'debit', label: 'Debit' },
                ]}
              />
              <div className={styles.filter}>
                <SelectField
                  aria-label="Category"
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  options={[
                    { value: '', label: 'All categories' },
                    ...categories.map((c) => ({ value: c, label: c })),
                  ]}
                />
              </div>
            </>
          }
        />
      </Card>
    </>
  );
}
