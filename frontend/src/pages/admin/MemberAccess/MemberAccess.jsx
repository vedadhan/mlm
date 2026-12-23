import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Tabs from '@/components/common/Tabs/Tabs';
import { RESTRICTIONS } from '@/config/permissions';
import useAsyncAction from '@/hooks/useAsyncAction';
import { queryState, useGetMembersQuery, useSetRestrictionsMutation } from '@/store/api';

import styles from './MemberAccess.module.scss';

const isRestricted = (m) => RESTRICTIONS.some((r) => m.restrictions?.[r.id]);

// Member → Block Member: switch login, payout view and withdrawals on/off per member. Takes effect
// immediately, even for a member who is signed in.
export default function MemberAccess() {
  const { data, loading } = queryState(useGetMembersQuery());
  const [setRestrictions] = useSetRestrictionsMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('all');
  const rows = data ?? [];

  const toggle = async (member, restriction) => {
    const on = !member.restrictions?.[restriction.id];
    await run(
      () =>
        setRestrictions({
          id: member.id,
          restrictions: { ...member.restrictions, [restriction.id]: on },
        }).unwrap(),
      `${restriction.label.replace(' blocked', '')} ${on ? 'blocked' : 'allowed'} for ${member.name}`,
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
    {
      key: 'status',
      header: 'Status',
      render: (m) => <StatusBadge status={m.restrictions?.login ? 'blocked' : m.status} />,
      value: (m) => (m.restrictions?.login ? 'blocked' : m.status),
    },
    ...RESTRICTIONS.map((r) => ({
      key: r.id,
      header: r.label.replace(' blocked', ''),
      value: (m) => (m.restrictions?.[r.id] ? 'Blocked' : 'Allowed'),
      render: (m) => {
        const blocked = Boolean(m.restrictions?.[r.id]);
        return (
          <label className={styles.switch} title={r.hint}>
            <input type="checkbox" checked={blocked} disabled={pending} onChange={() => toggle(m, r)} />
            <span className={styles.track} aria-hidden="true" />
            <span className={styles.text}>{blocked ? 'Blocked' : 'Allowed'}</span>
            <span className="visually-hidden">
              {r.label} for {m.name}
            </span>
          </label>
        );
      },
    })),
  ];

  const FILTERS = {
    all: () => true,
    restricted: isRestricted,
    blocked: (m) => Boolean(m.restrictions?.login),
  };

  return (
    <Card title="Block member" subtitle="Changes apply immediately. Hover a switch to see what it blocks.">
      <DataTable
        columns={columns}
        rows={rows.filter(FILTERS[filter])}
        loading={loading}
        searchKeys={['name', 'id', 'mobile']}
        exportName="member-access"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Restriction"
            tabs={[
              { id: 'all', label: 'All', count: rows.length },
              { id: 'restricted', label: 'Any restriction', count: rows.filter(FILTERS.restricted).length },
              { id: 'blocked', label: 'Login blocked', count: rows.filter(FILTERS.blocked).length },
            ]}
          />
        }
      />
    </Card>
  );
}
