import { ArrowRight } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import { formatCurrency, formatDateTime } from '@/utils/format';
import {
  queryState,
  useConvertToTopupMutation,
  useGetConversionsQuery,
  useGetTopupSummaryQuery,
  useGetWalletSummaryQuery,
} from '@/store/api';

import styles from '../wallet.module.scss';

const COLUMNS = [
  { key: 'id', header: 'Ref' },
  { key: 'date', header: 'Date', value: (c) => formatDateTime(c.date) },
  { key: 'from', header: 'From', value: () => 'Income wallet' },
  { key: 'to', header: 'To', value: () => 'Top-up wallet' },
  {
    key: 'amount',
    header: 'Amount',
    align: 'right',
    value: (c) => formatCurrency(c.amount),
    render: (c) => <span className="cell-strong">{formatCurrency(c.amount)}</span>,
  },
];

// Activation → Income to Top-up: spend earned income on activations without a bank round-trip
export default function IncomeToTopup() {
  const { user } = useAuth();
  const income = queryState(useGetWalletSummaryQuery(user.id));
  const topup = queryState(useGetTopupSummaryQuery(user.id));
  const history = queryState(useGetConversionsQuery(user.id));
  const [convert] = useConvertToTopupMutation();
  const { run, pending } = useAsyncAction();
  const [amount, setAmount] = useState('');
  const [error, setError] = useState('');

  const balance = income.data?.balance ?? 0;
  const value = Number(amount) || 0;

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!(value > 0)) return setError('Enter an amount');
    if (value > balance) return setError('Amount exceeds your income wallet balance');
    const ok = await run(
      () => convert({ memberId: user.id, form: { amount: value } }).unwrap(),
      `${formatCurrency(value)} moved to your top-up wallet`,
    );
    if (ok) setAmount('');
  };

  return (
    <>
      <Card
        title="Move income to top-up wallet"
        subtitle="No charges or TDS apply — the full amount is credited to your top-up wallet instantly."
      >
        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          <div className="grid-2">
            <div className={styles.balance}>
              <span>Income wallet</span>
              <strong>{income.data ? formatCurrency(balance) : '…'}</strong>
            </div>
            <div className={styles.balance}>
              <span>Top-up wallet</span>
              <strong>{topup.data ? formatCurrency(topup.data.balance) : '…'}</strong>
            </div>
          </div>
          <TextField
            label="Amount to move"
            type="number"
            prefix="₹"
            min={1}
            value={amount}
            onChange={(e) => {
              setAmount(e.target.value);
              setError('');
            }}
            error={error}
            hint={value > 0 ? `Income wallet after transfer: ${formatCurrency(balance - value)}` : undefined}
            required
          />
          <div>
            <Button type="submit" icon={ArrowRight} loading={pending}>
              Transfer now
            </Button>
          </div>
        </form>
      </Card>

      <Card title="Transfer history">
        <DataTable
          columns={COLUMNS}
          rows={history.data}
          loading={history.loading}
          exportName="income-to-topup"
          emptyTitle="No transfers yet"
        />
      </Card>
    </>
  );
}
