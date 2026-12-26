import { Package, Truck } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatCurrency, formatDate, formatDateTime, formatNumber } from '@/utils/format';
import { queryState, useGetActivationsQuery, useUpdateDeliveryMutation } from '@/store/api';

// "2 × Tonic, 1 × Soap"
const contents = (a) => a.items?.map((i) => `${i.qty} × ${i.name}`).join(', ') || '—';

const NEXT_STEP = {
  pending: { status: 'dispatched', label: 'Dispatch', icon: Truck },
  dispatched: { status: 'delivered', label: 'Mark delivered', icon: Package },
};

// Activation Report (every top-up) and Package Deliver Report (joining kits still to deliver) share this page
export default function Activations() {
  const { variant = 'report' } = useRouteHandle();
  const delivery = variant === 'delivery';
  const { data, loading } = queryState(useGetActivationsQuery());
  const [updateDelivery] = useUpdateDeliveryMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState(delivery ? 'pending' : 'all');
  const rows = data ?? [];

  const advance = async (activation) => {
    const next = NEXT_STEP[activation.deliveryStatus];
    await run(
      () => updateDelivery({ id: activation.id, status: next.status }).unwrap(),
      `${activation.packageName} ${next.status} for ${activation.memberName}`,
    );
  };

  const columns = [
    { key: 'id', header: 'Ref' },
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
    { key: 'amount', header: 'Amount', align: 'right', value: (a) => formatCurrency(a.amount) },
    { key: 'bv', header: 'BV', align: 'right', value: (a) => formatNumber(a.bv) },
    { key: 'mode', header: 'Mode' },
    { key: 'activatedAt', header: 'Activated', value: (a) => formatDateTime(a.activatedAt) },
    {
      key: 'deliveryStatus',
      header: 'Kit',
      render: (a) => <StatusBadge status={a.deliveryStatus} />,
      value: (a) => a.deliveryStatus,
    },
    ...(delivery
      ? [
          {
            key: 'items',
            header: 'Contents',
            render: (a) => <span className="cell-wrap">{contents(a)}</span>,
            value: contents,
          },
          { key: 'deliveredAt', header: 'Delivered on', value: (a) => formatDate(a.deliveredAt) },
          {
            key: 'actions',
            header: '',
            export: false,
            render: (a) => {
              const next = NEXT_STEP[a.deliveryStatus];
              return (
                next && (
                  <Button size="sm" icon={next.icon} disabled={pending} onClick={() => advance(a)}>
                    {next.label}
                  </Button>
                )
              );
            },
          },
        ]
      : []),
  ];

  const tabs = delivery
    ? [
        { id: 'pending', label: 'Pending', test: (a) => a.deliveryStatus === 'pending' },
        { id: 'dispatched', label: 'Dispatched', test: (a) => a.deliveryStatus === 'dispatched' },
        { id: 'delivered', label: 'Delivered', test: (a) => a.deliveryStatus === 'delivered' },
        { id: 'all', label: 'All', test: () => true },
      ]
    : [
        { id: 'all', label: 'All', test: () => true },
        {
          id: 'today',
          label: 'Today',
          test: (a) => new Date(a.activatedAt).toDateString() === new Date().toDateString(),
        },
        {
          id: 'month',
          label: 'This month',
          test: (a) =>
            new Date(a.activatedAt).getMonth() === new Date().getMonth() &&
            new Date(a.activatedAt).getFullYear() === new Date().getFullYear(),
        },
      ];
  const current = tabs.find((t) => t.id === filter) ?? tabs[0];
  const visible = rows.filter(current.test);
  const total = visible.reduce((t, a) => t + a.amount, 0);

  return (
    <Card
      title={delivery ? 'Package delivery' : 'Activation report'}
      subtitle={
        delivery
          ? 'Joining kits to dispatch and deliver after ID activation.'
          : `${visible.length} activations · ${formatCurrency(total)} turnover`
      }
    >
      <DataTable
        columns={columns}
        rows={visible}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName', 'packageName']}
        exportName={delivery ? 'package-delivery' : 'activation-report'}
        emptyTitle="Nothing here"
        toolbar={
          <Tabs
            value={current.id}
            onChange={setFilter}
            label="Filter"
            tabs={tabs.map((t) => ({ id: t.id, label: t.label, count: rows.filter(t.test).length }))}
          />
        }
      />
    </Card>
  );
}
