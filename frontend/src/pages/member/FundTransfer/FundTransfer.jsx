import { ArrowLeftRight } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useMemberLookup from '@/hooks/useMemberLookup';
import { formatCurrency, formatDate } from '@/utils/format';
import { queryState, useGetTopupSummaryQuery, useGetTransfersQuery, useTransferMutation } from '@/store/api';

import styles from '../wallet.module.scss';

const EMPTY = { toId: '', amount: '', remark: '' };

const COLUMNS = [
  { key: 'id', header: 'Ref' },
  { key: 'date', header: 'Date', value: (t) => formatDate(t.date) },
  {
    key: 'to',
    header: 'Transferred to',
    render: (t) => (
      <>
        <span className="cell-strong">{t.toName}</span>
        <span className="cell-sub">{t.toId}</span>
      </>
    ),
    value: (t) => `${t.toName} (${t.toId})`,
  },
  { key: 'remark', header: 'Remark' },
  {
    key: 'amount',
    header: 'Amount',
    align: 'right',
    value: (t) => formatCurrency(t.amount),
    render: (t) => <span className="amount-debit">− {formatCurrency(t.amount)}</span>,
  },
];

export default function FundTransfer() {
  const { user } = useAuth();
  const summary = queryState(useGetTopupSummaryQuery(user.id));
  const history = queryState(useGetTransfersQuery(user.id));
  const [transfer] = useTransferMutation();
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const balance = summary.data?.balance ?? 0;

  // Confirm the receiver's name before money moves
  const receiver = useMemberLookup(form.toId);

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const amount = Number(form.amount);
    const found = {};
    if (!receiver.name) found.toId = receiver.error || 'Enter a valid member ID';
    if (!(amount > 0)) found.amount = 'Enter an amount';
    else if (amount > balance) found.amount = 'Amount exceeds your top-up wallet balance';
    setErrors(found);
    if (Object.keys(found).length) return;

    const ok = await run(
      () => transfer({ memberId: user.id, form }).unwrap(),
      `${formatCurrency(amount)} transferred to ${receiver.name}`,
    );
    if (ok) setForm(EMPTY);
  };

  return (
    <>
      <Card
        title="Transfer top-up funds"
        subtitle="Send top-up balance to another member — for example so your team member can activate their ID."
      >
        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          <div className={styles.balance}>
            <span>Top-up wallet balance</span>
            <strong>{formatCurrency(balance)}</strong>
          </div>
          <div className="grid-2">
            <TextField
              label="Receiver member ID"
              placeholder="e.g. AYU100246"
              value={form.toId}
              onChange={update('toId')}
              error={errors.toId || receiver.error}
              hint={receiver.name ? `✓ ${receiver.name}` : undefined}
              required
            />
            <TextField
              label="Amount"
              type="number"
              prefix="₹"
              min={1}
              value={form.amount}
              onChange={update('amount')}
              error={errors.amount}
              required
            />
          </div>
          <TextField label="Remark (optional)" value={form.remark} onChange={update('remark')} />
          <div>
            <Button type="submit" icon={ArrowLeftRight} loading={pending}>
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
          exportName="fund-transfers"
          emptyTitle="No transfers yet"
        />
      </Card>
    </>
  );
}
