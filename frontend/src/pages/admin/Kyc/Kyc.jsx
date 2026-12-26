import { Check, Eye, X } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import FilePreview from '@/components/common/FilePreview/FilePreview';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { KYC_DOCUMENTS } from '@/config/company';
import { formatDate } from '@/utils/format';
import { queryState, useGetKycRequestsQuery, useReviewKycMutation } from '@/store/api';

export default function AdminKyc() {
  const { data, loading } = queryState(useGetKycRequestsQuery());
  const [reviewKyc] = useReviewKycMutation();
  const { run, pending } = useAsyncAction();
  // Pending / Verified / Rejected menu items open the matching tab
  const { variant = 'pending' } = useRouteHandle();
  const [filter, setFilter] = useState(variant);
  const [reviewing, setReviewing] = useState(null);
  const [documentId, setDocumentId] = useState(null);
  const [remark, setRemark] = useState('');
  const rows = data ?? [];

  const uploaded = KYC_DOCUMENTS.filter((d) => reviewing?.kyc?.[d.id]?.fileName);
  const shown = uploaded.find((d) => d.id === documentId) ?? uploaded[0];

  const open = (member) => {
    setReviewing(member);
    // Start with what is waiting for a decision
    setDocumentId(KYC_DOCUMENTS.find((d) => member.kyc?.[d.id]?.status === 'pending')?.id ?? null);
    setRemark('');
  };

  const review = async (status) => {
    const ok = await run(
      () => reviewKyc({ id: reviewing.id, status, remark: remark.trim() || null }).unwrap(),
      `KYC ${status} for ${reviewing.name}`,
    );
    if (ok) setReviewing(null);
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
    {
      key: 'documents',
      header: 'Documents',
      value: (m) =>
        KYC_DOCUMENTS.filter((d) => m.kyc?.[d.id]?.fileName)
          .map((d) => d.name)
          .join(', ') || '—',
    },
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
        m.kycStatus === 'not_uploaded' ? null : (
          <Button size="sm" variant="outline" icon={Eye} onClick={() => open(m)}>
            {m.kycStatus === 'pending' ? 'Review' : 'View'}
          </Button>
        ),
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
      <Modal
        open={Boolean(reviewing)}
        title={`KYC of ${reviewing?.name} (${reviewing?.id})`}
        size="lg"
        onClose={() => setReviewing(null)}
        footer={
          reviewing?.kycStatus === 'pending' && (
            <>
              <Button
                variant="danger"
                icon={X}
                disabled={pending || !remark.trim()}
                onClick={() => review('rejected')}
              >
                Reject
              </Button>
              <Button icon={Check} loading={pending} onClick={() => review('approved')}>
                Approve
              </Button>
            </>
          )
        }
      >
        <div className="detail-stack">
          {shown && (
            <>
              <Tabs
                value={shown.id}
                onChange={setDocumentId}
                label="Document"
                tabs={uploaded.map((d) => ({ id: d.id, label: d.name }))}
              />
              <p>
                <StatusBadge status={reviewing.kyc[shown.id].status} /> {reviewing.kyc[shown.id].fileName}
                {reviewing.kyc[shown.id].remark && ` — ${reviewing.kyc[shown.id].remark}`}
              </p>
              <FilePreview
                key={`${reviewing.id}-${shown.id}`}
                url={`/members/${reviewing.id}/kyc/${shown.id}/file`}
                title={shown.name}
              />
            </>
          )}
          {reviewing?.kycStatus === 'pending' && (
            <TextAreaField
              label="Remark (needed to reject, shown to the member)"
              hint="Your decision applies to every document that is pending."
              value={remark}
              onChange={(e) => setRemark(e.target.value)}
              maxLength={255}
              rows={2}
            />
          )}
        </div>
      </Modal>
    </Card>
  );
}
