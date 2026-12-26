import { Check, X } from 'lucide-react';
import { useState } from 'react';

import RejectModal from '@/components/admin/RejectModal/RejectModal';
import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatCurrency, formatDateTime } from '@/utils/format';
import { queryState, useGetWithdrawalsQuery, useReviewWithdrawalMutation } from '@/store/api';

const payeeRows = ({ net, bank }) => [
  ['Amount to transfer', formatCurrency(net)],
  ['Account holder', bank?.accountName],
  ['Account number', bank?.accountNumber],
  ['IFSC', bank?.ifsc],
  ['Bank', [bank?.bankName, bank?.branch].filter(Boolean).join(', ')],
];

export default function AdminWithdrawals() {
  const { data, loading } = queryState(useGetWithdrawalsQuery());
  const [reviewWithdrawal] = useReviewWithdrawalMutation();
  const { run, pending } = useAsyncAction();
  // Withdrawal Requests opens pending requests, Paid Payment the approved ones
  const { variant = 'pending' } = useRouteHandle();
  const [filter, setFilter] = useState(variant);
  const [rejecting, setRejecting] = useState(null);
  const [paying, setPaying] = useState(null);
  const [utr, setUtr] = useState('');
  const rows = data ?? [];

  const review = (request, decision) =>
    run(
      () => reviewWithdrawal({ id: request.id, ...decision }).unwrap(),
      `${request.id} ${decision.status === 'approved' ? 'approved & paid' : 'rejected'}`,
    );

  const closePayment = () => {
    setPaying(null);
    setUtr('');
  };
  const pay = async () => {
    if (await review(paying, { status: 'approved', utr: utr.trim() })) closePayment();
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
            <Button size="sm" icon={Check} disabled={pending} onClick={() => setPaying(w)}>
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
        open={Boolean(paying)}
        title={`Pay ${paying?.id}`}
        size="sm"
        onClose={closePayment}
        footer={
          <>
            <Button variant="ghost" onClick={closePayment}>
              Cancel
            </Button>
            <Button icon={Check} loading={pending} disabled={!utr.trim()} onClick={pay}>
              Mark as paid
            </Button>
          </>
        }
      >
        {paying && (
          <div className="detail-stack">
            <table className="detail-table">
              <tbody>
                {payeeRows(paying).map(([label, value]) => (
                  <tr key={label}>
                    <th scope="row">{label}</th>
                    <td>{value || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <TextField
              label="Bank reference (UTR)"
              hint="Transfer the money first, then enter the reference from your bank."
              value={utr}
              onChange={(e) => setUtr(e.target.value)}
              maxLength={60}
              required
            />
          </div>
        )}
      </Modal>
      <RejectModal
        request={rejecting}
        pending={pending}
        onClose={() => setRejecting(null)}
        onReject={(request, remark) => review(request, { status: 'rejected', remark })}
      />
    </Card>
  );
}
