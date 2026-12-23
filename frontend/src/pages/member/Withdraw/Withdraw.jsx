import { Banknote } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import { ADMIN_CHARGE_RATE, MIN_WITHDRAWAL } from '@/mocks/company';
import memberService from '@/services/memberService';
import walletService from '@/services/walletService';
import { formatCurrency, formatDate, formatDateTime } from '@/utils/format';

import styles from '../wallet.module.scss';

const COLUMNS = [
  { key: 'id', header: 'Request ID' },
  { key: 'requestedAt', header: 'Requested', value: (w) => formatDateTime(w.requestedAt) },
  { key: 'amount', header: 'Amount', align: 'right', value: (w) => formatCurrency(w.amount) },
  { key: 'charges', header: 'Charges', align: 'right', value: (w) => formatCurrency(w.charges) },
  { key: 'net', header: 'Net payable', align: 'right', value: (w) => formatCurrency(w.net) },
  {
    key: 'status',
    header: 'Status',
    render: (w) => <StatusBadge status={w.status} />,
    value: (w) => w.status,
  },
  { key: 'processedAt', header: 'Processed', value: (w) => formatDate(w.processedAt) },
  { key: 'utr', header: 'UTR / Remark', value: (w) => w.utr ?? w.remark ?? '—' },
];

export default function Withdraw() {
  const { user } = useAuth();
  const summary = useApi(() => walletService.getSummary(user.id), [user.id]);
  const history = useApi(() => walletService.getWithdrawals(user.id), [user.id]);
  const profile = useApi(() => memberService.getProfile(user.id), [user.id]);
  const { run, pending } = useAsyncAction();
  const [amount, setAmount] = useState('');
  const [error, setError] = useState('');

  const balance = summary.data?.balance ?? 0;
  const value = Number(amount) || 0;
  const charges = Math.round(value * ADMIN_CHARGE_RATE);
  const bank = profile.data?.bank;
  const hasBank = Boolean(bank?.accountNumber);

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (value < MIN_WITHDRAWAL) return setError(`Minimum withdrawal is ${formatCurrency(MIN_WITHDRAWAL)}`);
    if (value > balance) return setError('Amount exceeds your wallet balance');
    setError('');
    const ok = await run(
      () => walletService.withdraw(user.id, { amount: value }),
      'Withdrawal request submitted',
    );
    if (ok) {
      setAmount('');
      summary.reload();
      history.reload();
    }
    return undefined;
  };

  return (
    <>
      <div className="grid-2">
        <Card title="Request withdrawal" subtitle="Withdrawals are paid to your registered bank account.">
          <form className={styles.form} onSubmit={handleSubmit} noValidate>
            <div className={styles.balance}>
              <span>Available balance</span>
              <strong>{formatCurrency(balance)}</strong>
            </div>
            {!hasBank && (
              <p className={styles.notice}>
                Your bank details have not been added yet. Bank accounts are set up by the administrator.{' '}
                <Link to={ROUTES.MEMBER_SUPPORT}>Contact support →</Link>
              </p>
            )}
            <TextField
              label="Withdrawal amount"
              type="number"
              prefix="₹"
              min={MIN_WITHDRAWAL}
              value={amount}
              onChange={(e) => {
                setAmount(e.target.value);
                setError('');
              }}
              error={error}
              hint={`Minimum ${formatCurrency(MIN_WITHDRAWAL)}`}
              required
            />
            <dl className={styles.summary}>
              <div>
                <dt>Amount</dt>
                <dd>{formatCurrency(value)}</dd>
              </div>
              <div>
                <dt>Admin charges ({ADMIN_CHARGE_RATE * 100}%)</dt>
                <dd>− {formatCurrency(charges)}</dd>
              </div>
              <div className={styles.total}>
                <dt>You will receive</dt>
                <dd>{formatCurrency(Math.max(0, value - charges))}</dd>
              </div>
            </dl>
            <div>
              <Button type="submit" icon={Banknote} loading={pending} disabled={!hasBank}>
                Request withdrawal
              </Button>
            </div>
          </form>
        </Card>

        <Card title="Payout account" actions={<Link to={ROUTES.MEMBER_SUPPORT}>Request change</Link>}>
          {hasBank ? (
            <dl className={styles.summary}>
              <div>
                <dt>Account holder</dt>
                <dd>{bank.accountName}</dd>
              </div>
              <div>
                <dt>Account number</dt>
                <dd>•••• {bank.accountNumber.slice(-4)}</dd>
              </div>
              <div>
                <dt>IFSC</dt>
                <dd>{bank.ifsc}</dd>
              </div>
              <div>
                <dt>Bank</dt>
                <dd>{bank.bankName}</dd>
              </div>
            </dl>
          ) : (
            <p className="text-muted">No bank account added yet.</p>
          )}
          <p className="table-note">
            Requests are processed by the admin within 2–3 working days. KYC must be approved for payouts.
          </p>
        </Card>
      </div>

      <Card title="Withdrawal report">
        <DataTable
          columns={COLUMNS}
          rows={history.data}
          loading={history.loading}
          exportName="withdrawals"
          emptyTitle="No withdrawals yet"
        />
      </Card>
    </>
  );
}
