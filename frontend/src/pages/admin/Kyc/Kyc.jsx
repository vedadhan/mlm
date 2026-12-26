import { Check, Eye, X } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import FilePreview from '@/components/common/FilePreview/FilePreview';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatDate } from '@/utils/format';
import { kycDocuments } from '@/utils/kyc';
import { queryState, useGetKycRequestsQuery, useReviewKycMutation } from '@/store/api';

// A member with only some documents approved belongs under Approved too, or the approval would seem lost
const inTab = (member, tab) =>
  tab === 'all' || member.kycStatus === tab || (tab === 'approved' && member.kycStatus === 'partial');

const firstPending = (member) => kycDocuments(member).find((d) => d.status === 'pending')?.id ?? null;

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

  const documents = kycDocuments(reviewing);
  const shown =
    documents.find((d) => d.id === documentId) ?? documents.find((d) => d.fileName) ?? documents[0];

  const show = (id) => {
    setDocumentId(id);
    setRemark('');
  };

  // Starts with what is waiting for a decision
  const open = (member) => {
    setReviewing(member);
    show(firstPending(member));
  };

  const review = async (status) => {
    const member = await run(
      () =>
        reviewKyc({
          id: reviewing.id,
          documentId: shown.id,
          status,
          remark: remark.trim() || null,
        }).unwrap(),
      `${shown.name} ${status} for ${reviewing.name}`,
    );
    if (!member) return;
    // On to the next document, until none is waiting
    if (member.kycStatus === 'pending') open(member);
    else setReviewing(null);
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
      render: (m) =>
        kycDocuments(m).map((d) => (
          <div key={d.id}>
            {d.name} <StatusBadge status={d.status} />
          </div>
        )),
      value: (m) =>
        kycDocuments(m)
          .map((d) => `${d.name}: ${d.status.replace('_', ' ')}`)
          .join(', '),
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

  const count = (status) => rows.filter((m) => inTab(m, status)).length;

  return (
    <Card
      title="KYC verification"
      subtitle="Verify Aadhaar (address proof), PAN (age proof) and bank passbook."
    >
      <DataTable
        columns={columns}
        rows={rows.filter((m) => inTab(m, filter))}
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
          reviewing &&
          shown.status === 'pending' && (
            <>
              <Button
                variant="danger"
                icon={X}
                disabled={pending || !remark.trim()}
                onClick={() => review('rejected')}
              >
                Reject {shown.name}
              </Button>
              <Button icon={Check} loading={pending} onClick={() => review('approved')}>
                Approve {shown.name}
              </Button>
            </>
          )
        }
      >
        <div className="detail-stack">
          {reviewing && (
            <>
              <Tabs
                value={shown.id}
                onChange={show}
                label="Document"
                tabs={documents.map((d) => ({ id: d.id, label: d.name }))}
              />
              <p>
                <StatusBadge status={shown.status} /> {shown.fileName}
                {shown.remark && ` — ${shown.remark}`}
              </p>
              {shown.fileName ? (
                <FilePreview
                  key={`${reviewing.id}-${shown.id}`}
                  url={`/members/${reviewing.id}/kyc/${shown.id}/file`}
                  title={shown.name}
                />
              ) : (
                <EmptyState
                  title={`${shown.name} is not uploaded yet`}
                  text="The member has to upload it before you can review it."
                />
              )}
            </>
          )}
          {reviewing && shown.status === 'pending' && (
            <TextAreaField
              label="Remark (needed to reject, shown to the member)"
              hint={`Your decision applies to the ${shown.name} only.`}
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
