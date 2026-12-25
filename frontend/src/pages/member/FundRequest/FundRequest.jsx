import { Send } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { SelectField, TextField } from '@/components/common/Form/Form';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import { formatCurrency, formatDate } from '@/utils/format';
import { validate } from '@/utils/validation';
import {
  queryState,
  useGetCompanyBanksQuery,
  useGetMyFundRequestsQuery,
  useRequestFundMutation,
} from '@/store/api';

import styles from '../wallet.module.scss';

// Company collection accounts are managed by the admin (Company → Manage Bank)
const accountRows = (bank) =>
  [
    ['Account name', bank.accountName],
    ['Bank', bank.bankName],
    ['Account no.', bank.accountNumber],
    ['IFSC', bank.ifsc],
    ['Branch', bank.branch],
    ['UPI ID', bank.upi],
  ].filter(([, value]) => value);

const EMPTY = { amount: '', mode: 'UPI', utr: '' };
const RULES = {
  amount: (v) => (!(Number(v) >= 100) ? 'Minimum amount is ₹100' : ''),
  utr: (v) => (v.trim().length < 6 ? 'Enter the UTR / transaction reference' : ''),
};

const COLUMNS = [
  { key: 'id', header: 'Request ID' },
  { key: 'requestedAt', header: 'Date', value: (r) => formatDate(r.requestedAt) },
  { key: 'mode', header: 'Mode' },
  { key: 'utr', header: 'UTR / Reference' },
  { key: 'amount', header: 'Amount', align: 'right', value: (r) => formatCurrency(r.amount) },
  {
    key: 'status',
    header: 'Status',
    render: (r) => <StatusBadge status={r.status} />,
    value: (r) => r.status,
  },
  { key: 'remark', header: 'Remark', value: (r) => r.remark ?? '—' },
];

export default function FundRequest() {
  const { user } = useAuth();
  const history = queryState(useGetMyFundRequestsQuery(user.id));
  const banks = queryState(useGetCompanyBanksQuery());
  const [requestFund] = useRequestFundMutation();
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    const ok = await run(
      () => requestFund({ memberId: user.id, form }).unwrap(),
      'Fund request submitted for approval',
    );
    if (ok) setForm(EMPTY);
  };

  return (
    <>
      <div className="grid-2">
        <Card
          title="Request top-up funds"
          subtitle="Pay the company account, then submit the payment reference. Top-up funds are used to activate IDs."
        >
          <form className={styles.form} onSubmit={handleSubmit} noValidate>
            <TextField
              label="Amount"
              type="number"
              min={100}
              prefix="₹"
              value={form.amount}
              onChange={update('amount')}
              error={errors.amount}
              required
            />
            <SelectField
              label="Payment mode"
              options={['UPI', 'NEFT', 'IMPS', 'RTGS']}
              value={form.mode}
              onChange={update('mode')}
            />
            <TextField
              label="UTR / Transaction reference"
              value={form.utr}
              onChange={update('utr')}
              error={errors.utr}
              required
            />
            <Button type="submit" icon={Send} loading={pending}>
              Submit request
            </Button>
          </form>
        </Card>
        <Card title="Company bank details">
          <dl className={styles.summary}>
            {(banks.data ?? []).flatMap((bank) =>
              accountRows(bank).map(([label, value]) => (
                <div key={`${bank.id}-${label}`}>
                  <dt>{label}</dt>
                  <dd>{value}</dd>
                </div>
              )),
            )}
          </dl>
          <p className="table-note">
            Funds are credited to your top-up wallet after the admin verifies the payment.
          </p>
        </Card>
      </div>

      <Card title="Top-up request history">
        <DataTable
          columns={COLUMNS}
          rows={history.data}
          loading={history.loading}
          exportName="fund-requests"
          emptyTitle="No fund requests yet"
        />
      </Card>
    </>
  );
}
