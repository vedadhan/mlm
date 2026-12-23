import { Gift } from 'lucide-react';
import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import { formatDate } from '@/utils/format';
import { queryState, useDeliverRewardMutation, useGetRewardsQuery } from '@/store/api';

// Achiever → Deliver Reward: hand over the gift that comes with each rank and record it
export default function RewardDelivery() {
  const { data, loading } = queryState(useGetRewardsQuery());
  const [deliverReward] = useDeliverRewardMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('pending');
  const [delivering, setDelivering] = useState(null);
  const [remark, setRemark] = useState('');
  const rows = data ?? [];

  const deliver = async () => {
    const ok = await run(
      () => deliverReward({ id: delivering.id, remark }).unwrap(),
      `${delivering.gift} delivered to ${delivering.memberName}`,
    );
    if (ok) {
      setDelivering(null);
      setRemark('');
    }
  };

  const columns = [
    { key: 'id', header: 'Ref' },
    {
      key: 'member',
      header: 'Member',
      render: (r) => (
        <>
          <span className="cell-strong">{r.memberName}</span>
          <span className="cell-sub">{r.memberId}</span>
        </>
      ),
      value: (r) => `${r.memberName} (${r.memberId})`,
    },
    {
      key: 'rank',
      header: 'Rank',
      render: (r) => <Badge tone="brand">{r.rankName}</Badge>,
      value: (r) => r.rankName,
    },
    { key: 'gift', header: 'Reward' },
    { key: 'achievedAt', header: 'Achieved', value: (r) => formatDate(r.achievedAt) },
    { key: 'deliveredAt', header: 'Delivered', value: (r) => formatDate(r.deliveredAt) },
    { key: 'remark', header: 'Remark', value: (r) => r.remark ?? '—' },
    {
      key: 'status',
      header: 'Status',
      render: (r) => <StatusBadge status={r.status} />,
      value: (r) => r.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (r) =>
        r.status === 'pending' && (
          <Button size="sm" icon={Gift} onClick={() => setDelivering(r)}>
            Deliver
          </Button>
        ),
    },
  ];

  const count = (status) => rows.filter((r) => r.status === status).length;

  return (
    <Card title="Deliver reward" subtitle="Gifts members earn on reaching each rank.">
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((r) => r.status === filter)}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName', 'rankName', 'gift']}
        exportName="reward-delivery"
        emptyTitle="No rewards here"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Delivery status"
            tabs={[
              { id: 'pending', label: 'Pending', count: count('pending') },
              { id: 'delivered', label: 'Delivered', count: count('delivered') },
              { id: 'all', label: 'All', count: rows.length },
            ]}
          />
        }
      />
      <Modal
        open={Boolean(delivering)}
        title="Confirm reward delivery"
        onClose={() => setDelivering(null)}
        footer={
          <>
            <Button variant="ghost" onClick={() => setDelivering(null)}>
              Cancel
            </Button>
            <Button icon={Gift} loading={pending} onClick={deliver}>
              Mark delivered
            </Button>
          </>
        }
      >
        {delivering && (
          <div className="detail-stack">
            <p>
              <strong>{delivering.gift}</strong> for {delivering.memberName} ({delivering.memberId}) —{' '}
              {delivering.rankName}, achieved {formatDate(delivering.achievedAt)}.
            </p>
            <TextField
              label="Remark (optional)"
              placeholder="e.g. Courier AWB 12345 / handed over at branch"
              value={remark}
              onChange={(e) => setRemark(e.target.value)}
            />
          </div>
        )}
      </Modal>
    </Card>
  );
}
