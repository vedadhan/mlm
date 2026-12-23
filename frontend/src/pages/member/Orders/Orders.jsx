import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import OrderDetail from '@/components/order/OrderDetail/OrderDetail';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAuth from '@/hooks/useAuth';
import shopService from '@/services/shopService';
import { formatCurrency, formatDate } from '@/utils/format';

// "Undelivered" in the reference demo = processing + shipped
const FILTERS = {
  all: () => true,
  undelivered: (o) => o.status === 'processing' || o.status === 'shipped',
  delivered: (o) => o.status === 'delivered',
  cancelled: (o) => o.status === 'cancelled',
};

export default function Orders() {
  const { user } = useAuth();
  const { data, loading } = useApi(() => shopService.getOrders(user.id), [user.id]);
  const [filter, setFilter] = useState('all');
  const [selected, setSelected] = useState(null);
  const rows = data ?? [];

  const columns = [
    {
      key: 'id',
      header: 'Order ID',
      render: (o) => <span className="cell-strong">{o.id}</span>,
      value: (o) => o.id,
    },
    { key: 'date', header: 'Date', value: (o) => formatDate(o.date) },
    { key: 'items', header: 'Items', value: (o) => o.items.reduce((t, i) => t + i.qty, 0) },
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
      key: 'view',
      header: '',
      export: false,
      render: (o) => (
        <button type="button" className="link-button" onClick={() => setSelected(o)}>
          View
        </button>
      ),
    },
  ];

  const count = (key) => rows.filter(FILTERS[key]).length;

  return (
    <Card
      title="My orders"
      actions={
        <Button to={ROUTES.MEMBER_SHOP} size="sm">
          Order now
        </Button>
      }
    >
      <DataTable
        columns={columns}
        rows={rows.filter(FILTERS[filter])}
        loading={loading}
        searchKeys={['id']}
        searchPlaceholder="Search order ID"
        exportName="orders"
        emptyTitle="No orders here"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Order status"
            tabs={[
              { id: 'all', label: 'All', count: rows.length },
              { id: 'undelivered', label: 'Undelivered', count: count('undelivered') },
              { id: 'delivered', label: 'Delivered', count: count('delivered') },
              { id: 'cancelled', label: 'Cancelled', count: count('cancelled') },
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
