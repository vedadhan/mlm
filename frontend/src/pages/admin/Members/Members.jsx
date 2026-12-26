import { UserPlus } from 'lucide-react';
import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES, toPath } from '@/config/constants';
import { PERMISSIONS } from '@/config/permissions';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import usePlan from '@/hooks/usePlan';
import { formatDate, formatNumber } from '@/utils/format';
import { queryState, useGetMembersQuery, useSetRestrictionsMutation } from '@/store/api';

function MemberDetail({ member }) {
  const { rankName } = usePlan();
  const rows = [
    ['Member ID', member.id],
    ['Name', member.name],
    ['Mobile', member.mobile],
    ['Email', member.email],
    ['City / State', `${member.city}, ${member.state}`],
    ['Sponsor', member.sponsorId],
    ['Placement', member.position === 'left' ? 'Left' : 'Right'],
    ['Joined', formatDate(member.joinedAt)],
    ['Rank', rankName(member.rankLevel) ?? 'Unranked'],
    ['Self BV', formatNumber(member.selfBv)],
    ['Left / Right BV', `${formatNumber(member.leftBv ?? 0)} / ${formatNumber(member.rightBv ?? 0)}`],
    ['Login', member.hasLogin ? `Issued ${formatDate(member.loginIssuedAt)}` : 'Not issued'],
    [
      'Restrictions',
      Object.entries(member.restrictions ?? {})
        .filter(([, on]) => on)
        .map(([key]) => key)
        .join(', ') || 'None',
    ],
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

const isBlocked = (m) => Boolean(m.restrictions?.login);

export default function Members() {
  const { can } = useAuth();
  const { rankName } = usePlan();
  const { data, loading } = queryState(useGetMembersQuery());
  const [setRestrictions] = useSetRestrictionsMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('all');
  const [selected, setSelected] = useState(null);
  const rows = data ?? [];

  // Quick toggle of the login restriction; finer access controls live on Manage Member
  const toggleLogin = async (member) => {
    const block = !isBlocked(member);
    await run(
      () =>
        setRestrictions({ id: member.id, restrictions: { ...member.restrictions, login: block } }).unwrap(),
      `${member.name} ${block ? 'blocked' : 'unblocked'}`,
    );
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
      value: (m) => rankName(m.rankLevel) ?? '—',
      render: (m) => (m.rankLevel ? <Badge tone="brand">{rankName(m.rankLevel)}</Badge> : '—'),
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
      render: (m) => <StatusBadge status={isBlocked(m) ? 'blocked' : m.status} />,
      value: (m) => (isBlocked(m) ? 'blocked' : m.status),
    },
    {
      key: 'login',
      header: 'Login',
      render: (m) =>
        m.hasLogin ? (
          <Badge tone={m.mustChangePassword ? 'warning' : 'success'}>
            {m.mustChangePassword ? 'Temporary' : 'Issued'}
          </Badge>
        ) : (
          <Badge tone="neutral">Not issued</Badge>
        ),
      value: (m) => (m.hasLogin ? 'issued' : 'not issued'),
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
          {can(PERMISSIONS.MEMBERS_EDIT) && (
            <Button size="sm" variant="outline" to={toPath(ROUTES.ADMIN_MEMBER_MANAGE, { memberId: m.id })}>
              Manage
            </Button>
          )}
          {can(PERMISSIONS.MEMBERS_ACCESS) && (
            <Button
              size="sm"
              variant={isBlocked(m) ? 'outline' : 'ghost'}
              disabled={pending}
              onClick={() => toggleLogin(m)}
            >
              {isBlocked(m) ? 'Unblock' : 'Block'}
            </Button>
          )}
        </div>
      ),
    },
  ];

  const FILTERS = {
    all: () => true,
    active: (m) => m.status === 'active' && !isBlocked(m),
    inactive: (m) => m.status !== 'active' && !isBlocked(m),
    blocked: isBlocked,
    'no-login': (m) => !m.hasLogin,
  };
  const count = (id) => rows.filter(FILTERS[id]).length;

  return (
    <Card
      title="All members"
      subtitle={`${rows.length} registered members`}
      actions={
        can(PERMISSIONS.MEMBERS_CREATE) && (
          <Button size="sm" icon={UserPlus} to={ROUTES.ADMIN_MEMBER_CREATE}>
            Add member
          </Button>
        )
      }
    >
      <DataTable
        columns={columns}
        rows={rows.filter(FILTERS[filter])}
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
              { id: 'all', label: 'All', count: count('all') },
              { id: 'active', label: 'Active', count: count('active') },
              { id: 'inactive', label: 'Inactive', count: count('inactive') },
              { id: 'blocked', label: 'Blocked', count: count('blocked') },
              { id: 'no-login', label: 'No login', count: count('no-login') },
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
