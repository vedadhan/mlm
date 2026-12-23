import { Check, X } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { KYC_DOCUMENTS } from '@/mocks/company';
import { formatDate } from '@/utils/format';
import { queryState, useGetKycRequestsQuery, useReviewKycMutation } from '@/store/api';

export default function AdminKyc() {
  const { data, loading } = queryState(useGetKycRequestsQuery());
  const [reviewKyc] = useReviewKycMutation();
  const { run, pending } = useAsyncAction();
  // Pending / Verified / Rejected menu items open the matching tab
  const { variant = 'pending' } = useRouteHandle();
  const [filter, setFilter] = useState(variant);
  const rows = data ?? [];

  const review = async (member, status) => {
    await run(() => reviewKyc({ id: member.id, status }).unwrap(), `KYC ${status} for ${member.name}`);
  };

  const columns = [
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
    { key: 'mobile', header: 'Mobile' },
    { key: 'documents', header: 'Documents', value: () => KYC_DOCUMENTS.map((d) => d.name).join(', ') },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
    {
      key: 'kycStatus',
      header: 'Status',
      render: (m) => <StatusBadge status={m.kycStatus} />,
      value: (m) => m.kycStatus,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (m) =>
        m.kycStatus === 'pending' ? (
          <div className="row-actions">
            <Button size="sm" icon={Check} disabled={pending} onClick={() => review(m, 'approved')}>
              Approve
            </Button>
            <Button
              size="sm"
              variant="ghost"
              icon={X}
              disabled={pending}
              onClick={() => review(m, 'rejected')}
            >
              Reject
            </Button>
          </div>
        ) : null,
    },
  ];

  const count = (status) => rows.filter((m) => m.kycStatus === status).length;

  return (
    <Card
      title="KYC verification"
      subtitle="Verify Aadhaar (address proof), PAN (age proof) and bank passbook."
    >
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((m) => m.kycStatus === filter)}
        loading={loading}
        searchKeys={['name', 'id', 'mobile']}
        exportName="kyc-requests"
        emptyTitle="Nothing to review"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="KYC status"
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
