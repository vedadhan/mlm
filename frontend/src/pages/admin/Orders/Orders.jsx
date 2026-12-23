import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import OrderDetail from '@/components/order/OrderDetail/OrderDetail';
import useAsyncAction from '@/hooks/useAsyncAction';
import { formatCurrency, formatDate } from '@/utils/format';
import { queryState, useGetOrdersQuery, useUpdateOrderStatusMutation } from '@/store/api';

import styles from './Orders.module.scss';

const STATUSES = ['processing', 'shipped', 'delivered', 'cancelled'];

export default function AdminOrders() {
  const { data, loading } = queryState(useGetOrdersQuery());
  const [updateOrderStatus] = useUpdateOrderStatusMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('all');
  const [selected, setSelected] = useState(null);
  const rows = data ?? [];

  const changeStatus = async (order, status) => {
    await run(() => updateOrderStatus({ id: order.id, status }).unwrap(), `${order.id} marked ${status}`);
  };

  const columns = [
    {
      key: 'id',
      header: 'Order',
      render: (o) => <span className="cell-strong">{o.id}</span>,
      value: (o) => o.id,
    },
    {
      key: 'member',
      header: 'Member',
      render: (o) => (
        <>
          <span className="cell-strong">{o.memberName}</span>
          <span className="cell-sub">{o.memberId}</span>
        </>
      ),
      value: (o) => `${o.memberName} (${o.memberId})`,
    },
    { key: 'date', header: 'Date', value: (o) => formatDate(o.date) },
    { key: 'totalBv', header: 'BV', align: 'right' },
    { key: 'totalDp', header: 'Amount', align: 'right', value: (o) => formatCurrency(o.totalDp) },
    { key: 'paymentMode', header: 'Payment' },
    {
      key: 'status',
      header: 'Status',
      render: (o) => <StatusBadge status={o.status} />,
      value: (o) => o.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (o) => (
        <div className="row-actions">
          <button type="button" className="link-button" onClick={() => setSelected(o)}>
            View
          </button>
          <select
            className={styles.select}
            value={o.status}
            disabled={pending || o.status === 'cancelled' || o.status === 'delivered'}
            onChange={(e) => changeStatus(o, e.target.value)}
            aria-label={`Update status of ${o.id}`}
          >
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {s[0].toUpperCase() + s.slice(1)}
              </option>
            ))}
          </select>
        </div>
      ),
    },
  ];

  const count = (status) => rows.filter((o) => o.status === status).length;

  return (
    <Card title="Product orders">
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((o) => o.status === filter)}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName']}
        exportName="orders"
        emptyTitle="No orders"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Order status"
            tabs={[
              { id: 'all', label: 'All', count: rows.length },
              ...STATUSES.map((s) => ({ id: s, label: s[0].toUpperCase() + s.slice(1), count: count(s) })),
            ]}
          />
        }
      />
      <Modal open={Boolean(selected)} title="Order details" onClose={() => setSelected(null)} size="lg">
        {selected && <OrderDetail order={selected} />}
      </Modal>
    </Card>
  );
}
