import { Reply } from 'lucide-react';
import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { formatDateTime } from '@/utils/format';
import { queryState, useGetTicketsQuery, useReplyTicketMutation } from '@/store/api';

export default function AdminSupport() {
  const { data, loading } = queryState(useGetTicketsQuery());
  const [replyTicket] = useReplyTicketMutation();
  const { run, pending } = useAsyncAction();
  // Complaints and Suggestions share this page; the route handle picks the ticket kind
  const { variant: kind = 'complaint' } = useRouteHandle();
  const [filter, setFilter] = useState('open');
  const [replying, setReplying] = useState(null);
  const [reply, setReply] = useState('');
  const rows = (data ?? []).filter((t) => t.kind === kind);

  const send = async () => {
    const ok = await run(
      () => replyTicket({ id: replying.id, reply: reply.trim() }).unwrap(),
      'Reply sent and ticket resolved',
    );
    if (ok) {
      setReplying(null);
      setReply('');
    }
  };

  const columns = [
    { key: 'id', header: 'Ticket' },
    {
      key: 'member',
      header: 'Member',
      render: (t) => (
        <>
          <span className="cell-strong">{t.memberName}</span>
          <span className="cell-sub">{t.memberId}</span>
        </>
      ),
      value: (t) => `${t.memberName} (${t.memberId})`,
    },
    {
      key: 'kind',
      header: 'Type',
      render: (t) => <Badge tone="neutral">{t.kind}</Badge>,
      value: (t) => t.kind,
    },
    { key: 'subject', header: 'Subject', render: (t) => <span className="cell-wrap">{t.subject}</span> },
    { key: 'createdAt', header: 'Created', value: (t) => formatDateTime(t.createdAt) },
    {
      key: 'status',
      header: 'Status',
      render: (t) => <StatusBadge status={t.status} />,
      value: (t) => t.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (t) => (
        <Button
          size="sm"
          variant={t.status === 'open' ? 'primary' : 'ghost'}
          icon={Reply}
          onClick={() => setReplying(t)}
        >
          {t.status === 'open' ? 'Reply' : 'View'}
        </Button>
      ),
    },
  ];

  const count = (status) => rows.filter((t) => t.status === status).length;

  return (
    <Card
      title={kind === 'suggestion' ? 'Suggestions' : 'Complaints'}
      subtitle={
        kind === 'suggestion'
          ? 'Ideas and feedback sent by members'
          : 'Problems reported by members, including password reset requests'
      }
    >
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((t) => t.status === filter)}
        loading={loading}
        searchKeys={['id', 'memberId', 'memberName', 'subject']}
        exportName={kind === 'suggestion' ? 'suggestions' : 'complaints'}
        emptyTitle="No tickets"
        toolbar={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Ticket status"
            tabs={[
              { id: 'open', label: 'Open', count: count('open') },
              { id: 'resolved', label: 'Resolved', count: count('resolved') },
              { id: 'all', label: 'All', count: rows.length },
            ]}
          />
        }
      />
      <Modal
        open={Boolean(replying)}
        title={replying?.subject}
        onClose={() => setReplying(null)}
        footer={
          replying?.status === 'open' && (
            <>
              <Button variant="ghost" onClick={() => setReplying(null)}>
                Cancel
              </Button>
              <Button loading={pending} disabled={!reply.trim()} onClick={send}>
                Send reply & resolve
              </Button>
            </>
          )
        }
      >
        {replying && (
          <div className="detail-stack">
            <p className="table-note">
              {replying.id} · {replying.memberName} ({replying.memberId}) ·{' '}
              {formatDateTime(replying.createdAt)}
            </p>
            <p>{replying.message}</p>
            {replying.status === 'open' ? (
              <TextAreaField
                label="Your reply"
                value={reply}
                onChange={(e) => setReply(e.target.value)}
                rows={4}
              />
            ) : (
              <p className="table-note">
                <strong>Reply:</strong> {replying.reply ?? 'Resolved without a written reply.'}
              </p>
            )}
          </div>
        )}
      </Modal>
    </Card>
  );
}
