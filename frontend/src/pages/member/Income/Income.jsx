import { BadgePercent, IndianRupee, Landmark, ReceiptIndianRupee } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAuth from '@/hooks/useAuth';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import { ADMIN_CHARGE_RATE, INCENTIVE_TYPES, MATCHING_INCOME_PER_BV, TDS_RATE } from '@/mocks/company';
import incomeService from '@/services/incomeService';
import { formatCurrency, formatDate } from '@/utils/format';

const sum = (rows, key) => rows.reduce((t, r) => t + r[key], 0);

const MATCHING_COLUMNS = [
  {
    key: 'week',
    header: 'Week',
    render: (w) => (
      <>
        <span className="cell-strong">{w.week}</span>
        <span className="cell-sub">
          {formatDate(w.from)} – {formatDate(w.to)}
        </span>
      </>
    ),
    value: (w) => w.week,
  },
  { key: 'newLeft', header: 'New left BV', align: 'right' },
  { key: 'newRight', header: 'New right BV', align: 'right' },
  { key: 'leftBv', header: 'Total left', align: 'right' },
  { key: 'rightBv', header: 'Total right', align: 'right' },
  { key: 'matchedBv', header: 'Matched BV', align: 'right', render: (w) => <strong>{w.matchedBv}</strong> },
  {
    key: 'carry',
    header: 'Carry fwd (L / R)',
    align: 'right',
    value: (w) => `${w.carryLeft} / ${w.carryRight}`,
  },
  {
    key: 'amount',
    header: 'Bonus',
    align: 'right',
    value: (w) => formatCurrency(w.amount),
    render: (w) => <span className="amount-credit">{formatCurrency(w.amount)}</span>,
  },
];

export default function Income() {
  const { incomeType } = useParams();
  const { user } = useAuth();
  const type = INCENTIVE_TYPES.find((t) => t.id === incomeType);
  const [status, setStatus] = useState('all');
  const { data, loading } = useApi(
    () => incomeService.list(user.id, { type: incomeType }),
    [incomeType, user.id],
  );
  const isMatching = incomeType === 'matching-bonus';
  const matching = useApi(
    () => (isMatching ? incomeService.matching(user.id) : Promise.resolve([])),
    [isMatching],
  );
  useDocumentTitle(type?.name ?? 'Income Report');

  if (incomeType && !type) {
    return (
      <EmptyState
        title="Unknown income type"
        action={<Button to={ROUTES.MEMBER_INCOME_REPORT}>Go to income report</Button>}
      />
    );
  }

  const rows = data ?? [];
  const filtered = status === 'all' ? rows : rows.filter((r) => r.status === status);

  const columns = [
    { key: 'id', header: 'Ref' },
    { key: 'date', header: 'Date', value: (r) => formatDate(r.date) },
    ...(!type
      ? [
          {
            key: 'type',
            header: 'Income type',
            value: (r) => INCENTIVE_TYPES.find((t) => t.id === r.type)?.name,
          },
        ]
      : []),
    {
      key: 'description',
      header: 'Description',
      render: (r) => <span className="cell-wrap">{r.description}</span>,
    },
    { key: 'gross', header: 'Gross', align: 'right', value: (r) => formatCurrency(r.gross) },
    { key: 'tds', header: `TDS (${TDS_RATE * 100}%)`, align: 'right', value: (r) => formatCurrency(r.tds) },
    {
      key: 'adminCharge',
      header: `Admin (${ADMIN_CHARGE_RATE * 100}%)`,
      align: 'right',
      value: (r) => formatCurrency(r.adminCharge),
    },
    {
      key: 'net',
      header: 'Net',
      align: 'right',
      value: (r) => formatCurrency(r.net),
      render: (r) => <span className="amount-credit">{formatCurrency(r.net)}</span>,
    },
    {
      key: 'status',
      header: 'Status',
      render: (r) => <StatusBadge status={r.status} />,
      value: (r) => r.status,
    },
  ];

  return (
    <>
      <div className="grid-stats">
        <StatCard label="Gross income" value={formatCurrency(sum(rows, 'gross'))} icon={IndianRupee} />
        <StatCard label="TDS deducted" value={formatCurrency(sum(rows, 'tds'))} icon={Landmark} tone="blue" />
        <StatCard
          label="Admin charges"
          value={formatCurrency(sum(rows, 'adminCharge'))}
          icon={BadgePercent}
          tone="gold"
        />
        <StatCard
          label="Net income"
          value={formatCurrency(sum(rows, 'net'))}
          hint={`${formatCurrency(
            sum(
              rows.filter((r) => r.status === 'unpaid'),
              'net',
            ),
          )} unpaid`}
          icon={ReceiptIndianRupee}
        />
      </div>

      {isMatching && (
        <Card
          title="Weekly matching calculation"
          subtitle={`Matched BV = smaller of total left and right BV. Bonus = ₹${MATCHING_INCOME_PER_BV} per matched BV; the remainder carries forward.`}
        >
          <DataTable
            columns={MATCHING_COLUMNS}
            rows={matching.data}
            loading={matching.loading}
            pageSize={8}
            exportName="matching-bonus"
            emptyTitle="No matching yet"
            emptyText="Build both your left and right teams to start earning the matching bonus."
          />
        </Card>
      )}

      <Card
        title={type?.name ?? 'Income report'}
        subtitle={type?.short ?? 'All incentives credited to your account.'}
      >
        <DataTable
          columns={columns}
          rows={filtered}
          loading={loading}
          searchKeys={['id', 'description']}
          exportName={incomeType ?? 'income-report'}
          emptyTitle="No income records"
          emptyText="Incentives will appear here once they are calculated."
          toolbar={
            <Tabs
              value={status}
              onChange={setStatus}
              label="Payout status"
              tabs={[
                { id: 'all', label: 'All', count: rows.length },
                { id: 'paid', label: 'Paid', count: rows.filter((r) => r.status === 'paid').length },
                { id: 'unpaid', label: 'Unpaid', count: rows.filter((r) => r.status === 'unpaid').length },
              ]}
            />
          }
        />
        {type?.id === 'rank-award' && (
          <p className="table-note">
            Rank gifts are dispatched to your registered address. See{' '}
            <Link to={ROUTES.MEMBER_RANKS}>Ranks &amp; Rewards</Link> for your progress towards the next rank.
          </p>
        )}
      </Card>
    </>
  );
}
