import { Plus, Zap } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import { TextField } from '@/components/common/Form/Form';
import { ROUTES } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import usePlan from '@/hooks/usePlan';
import cx from '@/utils/cx';
import { formatCurrency, formatDateTime, formatNumber } from '@/utils/format';
import {
  queryState,
  useActivateIdMutation,
  useGetActivatableQuery,
  useGetMyActivationsQuery,
  useGetTopupSummaryQuery,
} from '@/store/api';

import walletStyles from '../wallet.module.scss';
import styles from './ActivateId.module.scss';

const HISTORY_COLUMNS = [
  { key: 'id', header: 'Ref' },
  { key: 'activatedAt', header: 'Date', value: (a) => formatDateTime(a.activatedAt) },
  {
    key: 'member',
    header: 'Member',
    render: (a) => (
      <>
        <span className="cell-strong">{a.memberName}</span>
        <span className="cell-sub">{a.memberId}</span>
      </>
    ),
    value: (a) => `${a.memberName} (${a.memberId})`,
  },
  { key: 'packageName', header: 'Package' },
  { key: 'bv', header: 'BV', align: 'right', value: (a) => formatNumber(a.bv) },
  {
    key: 'amount',
    header: 'Amount',
    align: 'right',
    value: (a) => formatCurrency(a.amount),
    render: (a) => <span className="amount-debit">− {formatCurrency(a.amount)}</span>,
  },
  {
    key: 'deliveryStatus',
    header: 'Kit',
    render: (a) => <StatusBadge status={a.deliveryStatus} />,
    value: (a) => a.deliveryStatus,
  },
];

// Package → Buy Now / Activation: pay a joining package from the top-up wallet to activate a free ID
export default function ActivateId() {
  const { user } = useAuth();
  const summary = queryState(useGetTopupSummaryQuery(user.id));
  const free = queryState(useGetActivatableQuery(user.id));
  const history = queryState(useGetMyActivationsQuery(user.id));
  const plan = usePlan();
  const { packages } = plan;
  const [activateId] = useActivateIdMutation();
  const { run, pending } = useAsyncAction();
  const [targetId, setTargetId] = useState('');
  const [packageId, setPackageId] = useState(null);
  const [error, setError] = useState('');

  if (plan.loading) return <Loader />;
  if (plan.error) return <EmptyState title="Could not load the packages" text={plan.error.message} />;
  const pkg = packages.find((p) => p.id === packageId) ?? packages[0];
  if (!pkg) return <EmptyState title="No packages available" text="Please check back later." />;

  const balance = summary.data?.balance ?? 0;
  const freeIds = free.data ?? [];
  const id = targetId.trim().toUpperCase();
  const target = freeIds.find((m) => m.id === id);
  const short = pkg.amount > balance;

  const choose = (memberId) => {
    setTargetId(memberId);
    setError('');
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!target) return setError('Enter a free (inactive) ID from your downline, or pick one below');
    if (short) return setError('Your top-up wallet balance is too low for this package');
    const ok = await run(
      () => activateId({ memberId: user.id, form: { targetId: id, packageId: pkg.id } }).unwrap(),
      `${target.name} (${target.id}) activated with ${pkg.name}`,
    );
    if (ok) setTargetId('');
  };

  const freeColumns = [
    {
      key: 'name',
      header: 'Member',
      render: (m) => (
        <>
          <span className="cell-strong">
            {m.name}
            {m.id === user.id && ' (you)'}
          </span>
          <span className="cell-sub">{m.id}</span>
        </>
      ),
      value: (m) => `${m.name} (${m.id})`,
    },
    { key: 'mobile', header: 'Mobile' },
    { key: 'position', header: 'Placement', value: (m) => (m.position === 'left' ? 'Left' : 'Right') },
    { key: 'sponsorId', header: 'Sponsor' },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDateTime(m.joinedAt) },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (m) => (
        <Button
          size="sm"
          variant={m.id === id ? 'primary' : 'outline'}
          icon={Zap}
          onClick={() => choose(m.id)}
        >
          {m.id === id ? 'Selected' : 'Select'}
        </Button>
      ),
    },
  ];

  return (
    <>
      <div className="grid-main-side">
        <Card
          title="Buy package / activate ID"
          subtitle="The package price is paid from your top-up wallet. Its BV is credited to the member and their whole upline."
        >
          <form className={walletStyles.form} onSubmit={handleSubmit} noValidate>
            <div className={walletStyles.balance}>
              <span>Top-up wallet balance</span>
              <strong>{summary.data ? formatCurrency(balance) : '…'}</strong>
            </div>

            <TextField
              label="Member ID to activate"
              placeholder={`e.g. ${freeIds[0]?.id ?? 'AYU100300'}`}
              value={targetId}
              onChange={(e) => choose(e.target.value)}
              hint={target ? `✓ ${target.name} — free ID` : undefined}
              error={error}
              required
            />

            <fieldset className={styles.packages}>
              <legend>Package</legend>
              {packages.map((p) => (
                <label key={p.id} className={cx(styles.package, p === pkg && styles.selected)}>
                  <input
                    type="radio"
                    name="package"
                    value={p.id}
                    checked={p === pkg}
                    onChange={() => setPackageId(p.id)}
                  />
                  <strong>{p.name}</strong>
                  <span className={styles.price}>{formatCurrency(p.amount)}</span>
                  <span className={styles.bv}>{formatNumber(p.bv)} BV</span>
                  {p.contents?.length > 0 && <span className={styles.bv}>{p.contents.join(', ')}</span>}
                </label>
              ))}
            </fieldset>

            <dl className={walletStyles.summary}>
              <div>
                <dt>Wallet balance</dt>
                <dd>{formatCurrency(balance)}</dd>
              </div>
              <div>
                <dt>Package price</dt>
                <dd>− {formatCurrency(pkg.amount)}</dd>
              </div>
              <div className={walletStyles.total}>
                <dt>Balance after activation</dt>
                <dd className={short ? 'amount-debit' : undefined}>{formatCurrency(balance - pkg.amount)}</dd>
              </div>
            </dl>

            {short && (
              <p className={walletStyles.notice}>
                Not enough balance. <Link to={ROUTES.MEMBER_FUND_REQUEST}>Request top-up funds</Link> or{' '}
                <Link to={ROUTES.MEMBER_INCOME_TO_TOPUP}>move income to top-up</Link>.
              </p>
            )}

            <div>
              <Button type="submit" icon={Zap} loading={pending} disabled={short}>
                Activate ID
              </Button>
            </div>
          </form>
        </Card>

        <Card title="How it works">
          <ol className={styles.steps}>
            <li>
              <strong>Add funds</strong> to your top-up wallet with a top-up request, a transfer from your
              upline, or by moving your own income.
            </li>
            <li>
              <strong>Pick a free ID</strong> — yours, or any inactive member in your downline.
            </li>
            <li>
              <strong>Choose a package.</strong> The member becomes active (paid) at once and the joining kit
              is queued for delivery.
            </li>
          </ol>
          <Button to={ROUTES.MEMBER_FUND_REQUEST} variant="outline" size="sm" icon={Plus}>
            Request top-up funds
          </Button>
        </Card>
      </div>

      <Card title="Free IDs in your team" subtitle={`${freeIds.length} members waiting for activation`}>
        <DataTable
          columns={freeColumns}
          rows={freeIds}
          loading={free.loading}
          searchKeys={['name', 'id', 'mobile', 'sponsorId']}
          searchPlaceholder="Search by name, ID or mobile"
          exportName="free-ids"
          emptyTitle="Everyone in your team is active"
        />
      </Card>

      <Card title="My activations" subtitle="IDs activated from your top-up wallet">
        <DataTable
          columns={HISTORY_COLUMNS}
          rows={history.data}
          loading={history.loading}
          searchKeys={['memberName', 'memberId', 'id']}
          exportName="my-activations"
          emptyTitle="No activations yet"
        />
      </Card>
    </>
  );
}
