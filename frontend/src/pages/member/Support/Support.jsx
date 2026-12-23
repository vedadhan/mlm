import { MessageSquarePlus } from 'lucide-react';
import { useState } from 'react';

import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { SelectField, TextAreaField, TextField } from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import Tabs from '@/components/common/Tabs/Tabs';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import { formatDateTime } from '@/utils/format';
import { validate } from '@/utils/validation';
import { queryState, useCreateTicketMutation, useGetMyTicketsQuery } from '@/store/api';

import styles from './Support.module.scss';

const EMPTY = { kind: 'complaint', subject: '', message: '' };
const RULES = {
  subject: (v) => (v.trim().length < 4 ? 'Enter a subject' : ''),
  message: (v) => (v.trim().length < 10 ? 'Describe the issue in at least 10 characters' : ''),
};

export default function Support() {
  const { user } = useAuth();
  const { data, loading } = queryState(useGetMyTicketsQuery(user.id));
  const [createTicket] = useCreateTicketMutation();
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [filter, setFilter] = useState('all');

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    const ok = await run(
      () => createTicket({ memberId: user.id, ticket: form }).unwrap(),
      form.kind === 'complaint' ? 'Complaint registered' : 'Thank you for your suggestion',
    );
    if (ok) setForm(EMPTY);
  };

  const tickets = (data ?? []).filter((t) => filter === 'all' || t.kind === filter);

  return (
    <div className="grid-main-side">
      <Card
        title="My tickets"
        actions={
          <Tabs
            value={filter}
            onChange={setFilter}
            label="Ticket type"
            tabs={[
              { id: 'all', label: 'All' },
              { id: 'complaint', label: 'Complaints' },
              { id: 'suggestion', label: 'Suggestions' },
            ]}
          />
        }
      >
        {loading ? (
          <Loader />
        ) : tickets.length ? (
          <ul className={styles.tickets}>
            {tickets.map((ticket) => (
              <li key={ticket.id}>
                <div className={styles.ticketHead}>
                  <strong>{ticket.subject}</strong>
                  <StatusBadge status={ticket.status} />
                </div>
                <span className={styles.meta}>
                  {ticket.id} · <Badge tone="neutral">{ticket.kind}</Badge> ·{' '}
                  {formatDateTime(ticket.createdAt)}
                </span>
                <p>{ticket.message}</p>
                {ticket.reply && (
                  <div className={styles.reply}>
                    <strong>Support team</strong>
                    <p>{ticket.reply}</p>
                  </div>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <EmptyState title="No tickets" text="Raise a complaint or share a suggestion using the form." />
        )}
      </Card>

      <Card title="New ticket" subtitle="Our team usually replies within 24 hours.">
        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          <SelectField
            label="Type"
            value={form.kind}
            onChange={update('kind')}
            options={[
              { value: 'complaint', label: 'Complaint' },
              { value: 'suggestion', label: 'Suggestion' },
            ]}
          />
          <TextField
            label="Subject"
            value={form.subject}
            onChange={update('subject')}
            error={errors.subject}
            required
          />
          <TextAreaField
            label="Message"
            value={form.message}
            onChange={update('message')}
            error={errors.message}
            rows={5}
            required
          />
          <Button type="submit" icon={MessageSquarePlus} loading={pending}>
            Submit
          </Button>
        </form>
      </Card>
    </div>
  );
}
