import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import { rankByLevel } from '@/mocks/company';
import adminService from '@/services/adminService';
import { formatDate, formatNumber } from '@/utils/format';

function MemberDetail({ member }) {
  const rows = [
    ['Member ID', member.id],
    ['Name', member.name],
    ['Mobile', member.mobile],
    ['Email', member.email],
    ['City / State', `${member.city}, ${member.state}`],
    ['Sponsor', member.sponsorId],
    ['Placement', member.position === 'left' ? 'Left' : 'Right'],
    ['Joined', formatDate(member.joinedAt)],
    ['Rank', rankByLevel(member.rankLevel)?.name ?? 'Unranked'],
    ['Self BV', formatNumber(member.selfBv)],
    ['Left / Right BV', `${formatNumber(member.leftBv ?? 0)} / ${formatNumber(member.rightBv ?? 0)}`],
  ];
  return (
    <table className="detail-table">
      <tbody>
        {rows.map(([label, value]) => (
          <tr key={label}>
            <th scope="row">{label}</th>
            <td>{value}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

export default function Members() {
  const { data, loading, reload } = useApi(() => adminService.getMembers());
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('all');
  const [selected, setSelected] = useState(null);
  const rows = data ?? [];

  const toggleStatus = async (member) => {
    const next = member.status === 'blocked' ? 'active' : 'blocked';
    const ok = await run(
      () => adminService.setMemberStatus(member.id, next),
      `${member.name} ${next === 'blocked' ? 'blocked' : 'unblocked'}`,
    );
    if (ok) reload();
  };

  const columns = [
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
    { key: 'city', header: 'City' },
    { key: 'sponsorId', header: 'Sponsor' },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
    {
      key: 'rank',
      header: 'Rank',
      value: (m) => rankByLevel(m.rankLevel)?.name ?? '—',
      render: (m) => (m.rankLevel ? <Badge tone="brand">{rankByLevel(m.rankLevel).name}</Badge> : '—'),
    },
    {
      key: 'kycStatus',
      header: 'KYC',
      render: (m) => <StatusBadge status={m.kycStatus} />,
      value: (m) => m.kycStatus,
    },
    {
      key: 'status',
      header: 'Status',
      render: (m) => <StatusBadge status={m.status} />,
      value: (m) => m.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (m) => (
        <div className="row-actions">
          <Button size="sm" variant="ghost" onClick={() => setSelected(m)}>
            View
          </Button>
          <Button
            size="sm"
            variant={m.status === 'blocked' ? 'outline' : 'ghost'}
            disabled={pending}
            onClick={() => toggleStatus(m)}
          >
            {m.status === 'blocked' ? 'Unblock' : 'Block'}
          </Button>
        </div>
      ),
    },
  ];

  const count = (status) => rows.filter((m) => m.status === status).length;

  return (
    <Card title="All members" subtitle={`${rows.length} registered members`}>
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((m) => m.status === filter)}
        loading={loading}
        searchKeys={['name', 'id', 'mobile', 'city', 'sponsorId']}
        searchPlaceholder="Search name, ID, mobile or city"
        exportName="members"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Member status"
            tabs={[
              { id: 'all', label: 'All', count: rows.length },
              { id: 'active', label: 'Active', count: count('active') },
              { id: 'inactive', label: 'Inactive', count: count('inactive') },
              { id: 'blocked', label: 'Blocked', count: count('blocked') },
            ]}
          />
        }
      />
      <Modal open={Boolean(selected)} title="Member details" onClose={() => setSelected(null)}>
        {selected && <MemberDetail member={selected} />}
      </Modal>
    </Card>
  );
}
