import { Search } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import { formatDate } from '@/utils/format';
// Same lookup layout as Edit Member Profile
import styles from '@/pages/admin/MemberEdit/MemberEdit.module.scss';
import { queryState, useGetAdminLevelWiseQuery, useGetTreeRootsQuery } from '@/store/api';

const MEMBER_COLUMNS = [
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
  { key: 'leg', header: 'Leg', value: (m) => (m.leg === 'left' ? 'Left' : 'Right') },
  { key: 'sponsorId', header: 'Sponsor' },
  { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
  {
    key: 'status',
    header: 'Status',
    render: (m) => <StatusBadge status={m.status} />,
    value: (m) => m.status,
  },
];

// Member → Level Wise Downline: members counted by depth below any member
export default function AdminLevelDownline() {
  // Until a member is entered, the one with the largest team is shown
  const roots = queryState(useGetTreeRootsQuery());
  const largest = roots.data?.[0]?.id ?? '';
  const [input, setInput] = useState(null);
  const [chosen, setMemberId] = useState(null);
  const memberId = chosen ?? largest;
  const [open, setOpen] = useState(null);
  const { data, loading, error } = queryState(useGetAdminLevelWiseQuery(memberId, { skip: !memberId }));

  // In a binary tree, level N can hold at most 2^N members
  const columns = [
    {
      key: 'level',
      header: 'Level',
      render: (l) => <span className="cell-strong">Level {l.level}</span>,
      value: (l) => l.level,
    },
    { key: 'capacity', header: 'Capacity', align: 'right', value: (l) => 2 ** l.level },
    { key: 'total', header: 'Members', align: 'right' },
    { key: 'active', header: 'Active', align: 'right' },
    { key: 'inactive', header: 'Inactive', align: 'right' },
    {
      key: 'fill',
      header: 'Filled',
      align: 'right',
      value: (l) => `${Math.round((l.total / 2 ** l.level) * 100)}%`,
    },
    {
      key: 'view',
      header: '',
      export: false,
      render: (l) => (
        <button type="button" className="link-button" onClick={() => setOpen(l)}>
          View members
        </button>
      ),
    },
  ];

  return (
    <>
      <Card title="Select member">
        <form
          className={styles.lookup}
          onSubmit={(e) => {
            e.preventDefault();
            if (input?.trim()) setMemberId(input.trim().toUpperCase());
          }}
        >
          <TextField
            label="Member ID"
            value={input ?? largest}
            onChange={(e) => setInput(e.target.value)}
            error={error?.message}
            hint={data && `${data.member.name} (${data.member.id})`}
          />
          <Button type="submit" icon={Search}>
            Show downline
          </Button>
        </form>
      </Card>
      <Card
        title="Level wise downline"
        subtitle={data ? `Downline of ${data.member.name} (${data.member.id})` : undefined}
      >
        <DataTable
          columns={columns}
          rows={error ? [] : data?.levels}
          loading={loading || roots.loading}
          rowKey="level"
          exportName={`level-downline-${memberId}`}
          emptyTitle="No downline yet"
        />
      </Card>
      <Modal
        open={Boolean(open)}
        title={`Level ${open?.level} members`}
        onClose={() => setOpen(null)}
        size="lg"
      >
        {open && (
          <DataTable
            columns={MEMBER_COLUMNS}
            rows={open.members}
            searchKeys={['name', 'id']}
            pageSize={8}
            exportName={`level-${open.level}-members`}
          />
        )}
      </Modal>
    </>
  );
}
