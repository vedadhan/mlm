import { Check, X } from 'lucide-react';
import { useState } from 'react';

import RejectModal from '@/components/admin/RejectModal/RejectModal';
import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatCurrency, formatDateTime } from '@/utils/format';
import { queryState, useGetFundRequestsQuery, useReviewFundRequestMutation } from '@/store/api';

export default function AdminFundRequests() {
  const { data, loading } = queryState(useGetFundRequestsQuery());
  const [reviewFundRequest] = useReviewFundRequestMutation();
  const { run, pending } = useAsyncAction();
  // Wallet Approve opens pending requests, Fund Rejected the rejected ones
  const { variant = 'pending' } = useRouteHandle();
  const [filter, setFilter] = useState(variant);
  const [rejecting, setRejecting] = useState(null);
  const rows = data ?? [];

  const review = (request, status, remark) =>
    run(() => reviewFundRequest({ id: request.id, status, remark }).unwrap(), `${request.id} ${status}`);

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
    { key: 'remark', header: 'Remark', value: (r) => r.remark ?? '—' },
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
            <Button size="sm" variant="ghost" icon={X} disabled={pending} onClick={() => setRejecting(r)}>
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
      <RejectModal
        request={rejecting}
        pending={pending}
        onClose={() => setRejecting(null)}
        onReject={(request, remark) => review(request, 'rejected', remark)}
      />
    </Card>
  );
}
