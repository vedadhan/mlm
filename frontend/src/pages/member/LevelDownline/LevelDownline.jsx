import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Loader from '@/components/common/Loader/Loader';
import Modal from '@/components/common/Modal/Modal';
import useApi from '@/hooks/useApi';
import useAuth from '@/hooks/useAuth';
import teamService from '@/services/teamService';
import { formatDate } from '@/utils/format';

export default function LevelDownline() {
  const { user } = useAuth();
  const { data: levels, loading } = useApi(() => teamService.getLevelWise(user.id), [user.id]);
  const [open, setOpen] = useState(null);

  if (loading) return <Loader />;

  // In a binary tree, level N can hold at most 2^N members
  const columns = [
    { key: 'level', header: 'Level', render: (l) => <span className="cell-strong">Level {l.level}</span> },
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

  const memberColumns = [
    {
      key: 'name',
      header: 'Member',
      render: (m) => (
        <>
          <span className="cell-strong">{m.name}</span>
          <span className="cell-sub">{m.id}</span>
        </>
      ),
    },
    { key: 'leg', header: 'Leg', value: (m) => (m.leg === 'left' ? 'Left' : 'Right') },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
    { key: 'status', header: 'Status', render: (m) => <StatusBadge status={m.status} /> },
  ];

  return (
    <Card title="Level wise downline" subtitle="Members counted by depth below you in the binary tree.">
      <DataTable
        columns={columns}
        rows={levels}
        rowKey="level"
        exportName="level-downline"
        emptyTitle="No downline yet"
      />
      <Modal
        open={Boolean(open)}
        title={`Level ${open?.level} members`}
        onClose={() => setOpen(null)}
        size="lg"
      >
        {open && (
          <DataTable columns={memberColumns} rows={open.members} searchKeys={['name', 'id']} pageSize={8} />
        )}
      </Modal>
    </Card>
  );
}
