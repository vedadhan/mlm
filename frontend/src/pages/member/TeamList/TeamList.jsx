import { UserCheck, UserX, Users } from 'lucide-react';
import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import StatCard from '@/components/common/StatCard/StatCard';
import Tabs from '@/components/common/Tabs/Tabs';
import useAuth from '@/hooks/useAuth';
import useRouteHandle from '@/hooks/useRouteHandle';
import usePlan from '@/hooks/usePlan';
import { formatDate, formatNumber } from '@/utils/format';
import { queryState, useGetDirectQuery, useGetDownlineQuery } from '@/store/api';

const DESCRIPTIONS = {
  direct: 'Members you have personally sponsored.',
  left: 'Everyone placed under your left leg.',
  right: 'Everyone placed under your right leg.',
  all: 'Your complete downline across both legs.',
};

// One page for Direct / Left / Right / All downline — the route handle picks the variant.
// "Paid" = active (has purchased), "Unpaid" = inactive, matching the demo's paid/unpaid lists.
export default function TeamList() {
  const { variant = 'all', title } = useRouteHandle();
  const { user } = useAuth();
  const { rankName } = usePlan();
  const [status, setStatus] = useState('all');
  // Direct team and the left / right / all downline come from different endpoints; only one is fetched
  const direct = queryState(useGetDirectQuery(user.id, { skip: variant !== 'direct' }));
  const downline = queryState(
    useGetDownlineQuery({ memberId: user.id, side: variant }, { skip: variant === 'direct' }),
  );
  const { data, loading } = variant === 'direct' ? direct : downline;

  const rows = data ?? [];
  const active = rows.filter((m) => m.status === 'active');
  const filtered = status === 'all' ? rows : rows.filter((m) => m.status === status);

  const columns = [
    { key: 'index', header: '#', render: (_, i) => i + 1, export: false },
    {
      key: 'name',
      header: 'Member',
      render: (m) => (
        <>
          <span className="cell-strong">{m.name}</span>
          <span className="cell-sub">{m.id}</span>
        </>
      ),
      value: (m) => `${m.name} (${m.id})`,
    },
    { key: 'mobile', header: 'Mobile' },
    ...(variant !== 'direct'
      ? [{ key: 'level', header: 'Level', align: 'center', value: (m) => m.level }]
      : []),
    {
      key: 'position',
      header: 'Placement',
      value: (m) => (m.position === 'left' ? 'Left' : 'Right'),
    },
    { key: 'sponsorId', header: 'Sponsor' },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
    {
      key: 'rank',
      header: 'Rank',
      value: (m) => rankName(m.rankLevel) ?? '—',
      render: (m) => (m.rankLevel ? <Badge tone="brand">{rankName(m.rankLevel)}</Badge> : '—'),
    },
    { key: 'selfBv', header: 'Self BV', align: 'right', value: (m) => formatNumber(m.selfBv) },
    {
      key: 'status',
      header: 'Status',
      render: (m) => <StatusBadge status={m.status} />,
      value: (m) => m.status,
    },
  ];

  return (
    <>
      <div className="grid-stats">
        <StatCard label="Total members" value={rows.length} icon={Users} />
        <StatCard label="Active (paid)" value={active.length} icon={UserCheck} tone="green" />
        <StatCard label="Inactive (unpaid)" value={rows.length - active.length} icon={UserX} tone="red" />
      </div>
      <Card title={title} subtitle={DESCRIPTIONS[variant]}>
        <DataTable
          columns={columns}
          rows={filtered}
          loading={loading}
          searchKeys={['name', 'id', 'mobile', 'sponsorId']}
          searchPlaceholder="Search by name, ID or mobile"
          exportName={`${variant}-team`}
          emptyTitle="No members yet"
          emptyText="Share your referral link to grow this team."
          toolbar={
            <Tabs
              value={status}
              onChange={setStatus}
              label="Member status"
              tabs={[
                { id: 'all', label: 'All', count: rows.length },
                { id: 'active', label: 'Paid', count: active.length },
                { id: 'inactive', label: 'Unpaid', count: rows.length - active.length },
              ]}
            />
          }
        />
      </Card>
    </>
  );
}
