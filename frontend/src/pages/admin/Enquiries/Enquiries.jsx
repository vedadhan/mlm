import { Mail, Reply } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import { formatDateTime } from '@/utils/format';
import { queryState, useGetEnquiriesQuery, useReplyEnquiryMutation } from '@/store/api';

// Support → View Enquiry: messages sent from the public Contact page
export default function Enquiries() {
  const { data, loading } = queryState(useGetEnquiriesQuery());
  const [replyEnquiry] = useReplyEnquiryMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('open');
  const [viewing, setViewing] = useState(null);
  const [note, setNote] = useState('');
  const rows = data ?? [];

  const resolve = async () => {
    const ok = await run(
      () => replyEnquiry({ id: viewing.id, reply: note }).unwrap(),
      'Enquiry marked as resolved',
    );
    if (ok) {
      setViewing(null);
      setNote('');
    }
  };

  const columns = [
    { key: 'id', header: 'Ref' },
    {
      key: 'name',
      header: 'From',
      render: (e) => (
        <>
          <span className="cell-strong">{e.name}</span>
          <span className="cell-sub">
            {e.email}
            {e.mobile && ` · ${e.mobile}`}
          </span>
        </>
      ),
      value: (e) => `${e.name} <${e.email}> ${e.mobile ?? ''}`,
    },
    { key: 'subject', header: 'Subject', render: (e) => <span className="cell-wrap">{e.subject}</span> },
    { key: 'createdAt', header: 'Received', value: (e) => formatDateTime(e.createdAt) },
    {
      key: 'status',
      header: 'Status',
      render: (e) => <StatusBadge status={e.status} />,
      value: (e) => e.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (e) => (
        <Button
          size="sm"
          variant={e.status === 'open' ? 'primary' : 'ghost'}
          icon={Reply}
          onClick={() => setViewing(e)}
        >
          {e.status === 'open' ? 'Respond' : 'View'}
        </Button>
      ),
    },
  ];

  const count = (status) => rows.filter((e) => e.status === status).length;

  return (
    <Card title="Website enquiries" subtitle="Sent by visitors from the Contact Us page.">
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((e) => e.status === filter)}
        loading={loading}
        searchKeys={['id', 'name', 'email', 'mobile', 'subject']}
        exportName="enquiries"
        emptyTitle="No enquiries"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Enquiry status"
            tabs={[
              { id: 'open', label: 'Open', count: count('open') },
              { id: 'resolved', label: 'Resolved', count: count('resolved') },
              { id: 'all', label: 'All', count: rows.length },
            ]}
          />
        }
      />
      <Modal
        open={Boolean(viewing)}
        title={viewing?.subject}
        onClose={() => setViewing(null)}
        footer={
          viewing?.status === 'open' && (
            <>
              <Button variant="ghost" icon={Mail} onClick={() => window.open(`mailto:${viewing.email}`)}>
                Email
              </Button>
              <Button loading={pending} onClick={resolve}>
                Mark resolved
              </Button>
            </>
          )
        }
      >
        {viewing && (
          <div className="detail-stack">
            <p className="table-note">
              {viewing.id} · {viewing.name} · {viewing.email}
              {viewing.mobile && ` · ${viewing.mobile}`} · {formatDateTime(viewing.createdAt)}
            </p>
            <p>{viewing.message}</p>
            {viewing.status === 'open' ? (
              <TextAreaField
                label="Note (how it was handled)"
                value={note}
                onChange={(e) => setNote(e.target.value)}
                rows={3}
              />
            ) : (
              <p className="table-note">
                <strong>Note:</strong> {viewing.reply ?? 'Resolved.'}
              </p>
            )}
          </div>
        )}
      </Modal>
    </Card>
  );
}
