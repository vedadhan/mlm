import { Check, X } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatCurrency, formatDateTime } from '@/utils/format';
import { queryState, useGetWithdrawalsQuery, useReviewWithdrawalMutation } from '@/store/api';

export default function AdminWithdrawals() {
  const { data, loading } = queryState(useGetWithdrawalsQuery());
  const [reviewWithdrawal] = useReviewWithdrawalMutation();
  const { run, pending } = useAsyncAction();
  // Withdrawal Requests opens pending requests, Paid Payment the approved ones
  const { variant = 'pending' } = useRouteHandle();
  const [filter, setFilter] = useState(variant);
  const [rejecting, setRejecting] = useState(null);
  const [remark, setRemark] = useState('');
  const rows = data ?? [];

  const review = async (request, status, note = null) => {
    const ok = await run(
      () => reviewWithdrawal({ id: request.id, status, remark: note }).unwrap(),
      `${request.id} ${status === 'approved' ? 'approved & paid' : 'rejected'}`,
    );
    if (ok) {
      setRejecting(null);
      setRemark('');
    }
  };

  const columns = [
    { key: 'id', header: 'Request' },
    {
      key: 'member',
      header: 'Member',
      render: (w) => (
        <>
          <span className="cell-strong">{w.memberName}</span>
          <span className="cell-sub">{w.memberId}</span>
        </>
      ),
      value: (w) => `${w.memberName} (${w.memberId})`,
    },
    { key: 'requestedAt', header: 'Requested', value: (w) => formatDateTime(w.requestedAt) },
    { key: 'amount', header: 'Amount', align: 'right', value: (w) => formatCurrency(w.amount) },
    { key: 'charges', header: 'Charges', align: 'right', value: (w) => formatCurrency(w.charges) },
    { key: 'net', header: 'Net payable', align: 'right', value: (w) => formatCurrency(w.net) },
    {
      key: 'status',
      header: 'Status',
      render: (w) => <StatusBadge status={w.status} />,
      value: (w) => w.status,
    },
    { key: 'utr', header: 'UTR / Remark', value: (w) => w.utr ?? w.remark ?? '—' },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (w) =>
        w.status === 'pending' ? (
          <div className="row-actions">
            <Button size="sm" icon={Check} disabled={pending} onClick={() => review(w, 'approved')}>
              Pay
            </Button>
            <Button size="sm" variant="ghost" icon={X} disabled={pending} onClick={() => setRejecting(w)}>
              Reject
            </Button>
          </div>
        ) : null,
    },
  ];

  const count = (status) => rows.filter((w) => w.status === status).length;

  return (
    <Card title="Withdrawal requests" subtitle="Approve to release payment to the member's bank account.">
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((w) => w.status === filter)}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName']}
        exportName="withdrawal-requests"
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
      <Modal
        open={Boolean(rejecting)}
        title={`Reject ${rejecting?.id}`}
        size="sm"
        onClose={() => setRejecting(null)}
        footer={
          <>
            <Button variant="ghost" onClick={() => setRejecting(null)}>
              Cancel
            </Button>
            <Button
              variant="danger"
              loading={pending}
              disabled={!remark.trim()}
              onClick={() => review(rejecting, 'rejected', remark.trim())}
            >
              Reject request
            </Button>
          </>
        }
      >
        <TextAreaField
          label="Reason (shown to the member)"
          value={remark}
          onChange={(e) => setRemark(e.target.value)}
          rows={3}
          required
        />
      </Modal>
    </Card>
  );
}
