import { BadgePercent, Clock, IndianRupee, Landmark } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES } from '@/config/constants';
import useRouteHandle from '@/hooks/useRouteHandle';
import { INCENTIVE_TYPES } from '@/config/company';
import { formatCurrency, formatDate } from '@/utils/format';
import { queryState, useGetAllIncomesQuery } from '@/store/api';

const sum = (list, key) => list.reduce((t, i) => t + i[key], 0);
const typeName = (id) => INCENTIVE_TYPES.find((t) => t.id === id)?.name ?? id;

const COLUMNS = [
  { key: 'id', header: 'Ref' },
  { key: 'date', header: 'Date', value: (i) => formatDate(i.date) },
  {
    key: 'member',
    header: 'Member',
    render: (i) => (
      <>
        <span className="cell-strong">{i.memberName}</span>
        <span className="cell-sub">{i.memberId}</span>
      </>
    ),
    value: (i) => `${i.memberName} (${i.memberId})`,
  },
  { key: 'type', header: 'Income type', value: (i) => typeName(i.type) },
  {
    key: 'description',
    header: 'Details',
    render: (i) => <span className="cell-wrap">{i.description}</span>,
  },
  { key: 'gross', header: 'Gross', align: 'right', value: (i) => formatCurrency(i.gross) },
  { key: 'tds', header: 'TDS', align: 'right', value: (i) => formatCurrency(i.tds) },
  { key: 'adminCharge', header: 'Admin', align: 'right', value: (i) => formatCurrency(i.adminCharge) },
  { key: 'net', header: 'Net', align: 'right', value: (i) => formatCurrency(i.net) },
  {
    key: 'status',
    header: 'Status',
    render: (i) => <StatusBadge status={i.status} />,
    value: (i) => i.status,
  },
];

const MEMBER_COLUMNS = [
  {
    key: 'member',
    header: 'Member',
    render: (m) => (
      <>
        <span className="cell-strong">{m.memberName}</span>
        <span className="cell-sub">{m.id}</span>
      </>
    ),
    value: (m) => `${m.memberName} (${m.id})`,
  },
  { key: 'count', header: 'Entries', align: 'right' },
  { key: 'gross', header: 'Gross', align: 'right', value: (m) => formatCurrency(m.gross) },
  { key: 'deductions', header: 'TDS + Admin', align: 'right', value: (m) => formatCurrency(m.deductions) },
  { key: 'net', header: 'Net', align: 'right', value: (m) => formatCurrency(m.net) },
];

function byMember(incomes) {
  const rows = new Map();
  incomes.forEach((i) => {
    const row = rows.get(i.memberId) ?? {
      id: i.memberId,
      memberName: i.memberName,
      count: 0,
      gross: 0,
      deductions: 0,
      net: 0,
    };
    row.count += 1;
    row.gross += i.gross;
    row.deductions += i.tds + i.adminCharge;
    row.net += i.net;
    rows.set(i.memberId, row);
  });
  return [...rows.values()].sort((a, b) => b.net - a.net);
}

// Income Detail (all types), one page per income type, and Running Income (the unpaid current cycle)
export default function IncomeReport() {
  const { variant, title } = useRouteHandle();
  const running = variant === 'running';
  const { data, loading } = queryState(useGetAllIncomesQuery());
  const [view, setView] = useState('entries');
  const [status, setStatus] = useState(running ? 'unpaid' : 'all');

  const scoped = (data ?? []).filter((i) => !variant || running || i.type === variant);
  const rows = scoped.filter((i) => status === 'all' || i.status === status);

  return (
    <>
      <div className="grid-stats">
        <StatCard label="Gross income" value={formatCurrency(sum(rows, 'gross'))} icon={IndianRupee} />
        <StatCard label="TDS" value={formatCurrency(sum(rows, 'tds'))} icon={Landmark} tone="blue" />
        <StatCard
          label="Admin charges"
          value={formatCurrency(sum(rows, 'adminCharge'))}
          icon={BadgePercent}
          tone="gold"
        />
        <StatCard
          label={running ? 'Net payable' : 'Unpaid (current cycle)'}
          value={formatCurrency(
            sum(
              scoped.filter((i) => i.status === 'unpaid'),
              'net',
            ),
          )}
          icon={Clock}
          tone="red"
          to={ROUTES.ADMIN_PAYOUTS}
        />
      </div>
      <Card
        title={title}
        subtitle={
          running
            ? 'Incomes calculated in the current cycle, not yet released to member wallets.'
            : 'Incentives calculated for members, with TDS and admin charges.'
        }
        actions={
          running && (
            <Button size="sm" to={ROUTES.ADMIN_PAYOUTS}>
              Go to Make Payment
            </Button>
          )
        }
      >
        <DataTable
          key={view}
          columns={view === 'entries' ? COLUMNS : MEMBER_COLUMNS}
          rows={view === 'entries' ? rows : byMember(rows)}
          loading={loading}
          searchKeys={
            view === 'entries' ? ['id', 'memberId', 'memberName', 'description'] : ['id', 'memberName']
          }
          exportName={`${variant ?? 'income'}-${view}`}
          emptyTitle="No incomes"
          toolbar={
            <>
              <Tabs
                value={view}
                onChange={setView}
                label="View"
                tabs={[
                  { id: 'entries', label: 'Entries' },
                  { id: 'members', label: 'Member wise' },
                ]}
              />
              {!running && (
                <Tabs
                  value={status}
                  onChange={setStatus}
                  label="Payout status"
                  tabs={[
                    { id: 'all', label: 'All', count: scoped.length },
                    { id: 'paid', label: 'Paid', count: scoped.filter((i) => i.status === 'paid').length },
                    {
                      id: 'unpaid',
                      label: 'Unpaid',
                      count: scoped.filter((i) => i.status === 'unpaid').length,
                    },
                  ]}
                />
              )}
            </>
          }
        />
      </Card>
    </>
  );
}
