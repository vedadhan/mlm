import { Check, X } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Tabs from '@/components/common/Tabs/Tabs';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import adminService from '@/services/adminService';
import { formatCurrency, formatDateTime } from '@/utils/format';

export default function AdminFundRequests() {
  const { data, loading, reload } = useApi(() => adminService.getFundRequests());
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('pending');
  const rows = data ?? [];

  const review = async (request, status) => {
    const ok = await run(() => adminService.reviewFundRequest(request.id, status), `${request.id} ${status}`);
    if (ok) reload();
  };

  const columns = [
    { key: 'id', header: 'Request' },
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
    { key: 'requestedAt', header: 'Requested', value: (r) => formatDateTime(r.requestedAt) },
    { key: 'mode', header: 'Mode' },
    { key: 'utr', header: 'UTR / Reference' },
    { key: 'amount', header: 'Amount', align: 'right', value: (r) => formatCurrency(r.amount) },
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
        r.status === 'pending' ? (
          <div className="row-actions">
            <Button size="sm" icon={Check} disabled={pending} onClick={() => review(r, 'approved')}>
              Credit wallet
            </Button>
            <Button
              size="sm"
              variant="ghost"
              icon={X}
              disabled={pending}
              onClick={() => review(r, 'rejected')}
            >
              Reject
            </Button>
          </div>
        ) : null,
    },
  ];

  const count = (status) => rows.filter((r) => r.status === status).length;

  return (
    <Card
      title="Wallet fund requests"
      subtitle="Verify the UTR against the company bank statement before crediting."
    >
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((r) => r.status === filter)}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName', 'utr']}
        exportName="fund-requests"
        emptyTitle="No requests"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Request status"
            tabs={[
              { id: 'pending', label: 'Pending', count: count('pending') },
              { id: 'approved', label: 'Approved', count: count('approved') },
              { id: 'rejected', label: 'Rejected', count: count('rejected') },
              { id: 'all', label: 'All', count: rows.length },
            ]}
          />
        }
      />
    </Card>
  );
}
