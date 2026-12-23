import { Check, X } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';

import { CredentialFields, IssuedCredentials } from '@/components/admin/Credentials/Credentials';
import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES, toPath } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import { formatDateTime } from '@/utils/format';
import { EMPTY_LOGIN, passwordError } from '@/utils/password';
import {
  queryState,
  useApproveJoinRequestMutation,
  useGetJoinRequestsQuery,
  useRejectJoinRequestMutation,
} from '@/store/api';

// Public sign-ups land here. Approving creates the member and issues their Member ID + password.
export default function JoinRequests() {
  const { data, loading } = queryState(useGetJoinRequestsQuery());
  const [approveJoinRequest] = useApproveJoinRequestMutation();
  const [rejectJoinRequest] = useRejectJoinRequestMutation();
  const { run, pending } = useAsyncAction();
  const [filter, setFilter] = useState('pending');
  const [approving, setApproving] = useState(null);
  const [rejecting, setRejecting] = useState(null);
  const [login, setLogin] = useState(EMPTY_LOGIN);
  const [remark, setRemark] = useState('');
  const [error, setError] = useState('');
  const [issued, setIssued] = useState(null);
  const rows = data ?? [];

  const openApprove = (request) => {
    setLogin(EMPTY_LOGIN);
    setError('');
    setApproving(request);
  };

  const approve = async () => {
    const invalid = login.password && passwordError(login.password);
    setError(invalid || '');
    if (invalid) return;
    const result = await run(
      () => approveJoinRequest({ id: approving.id, login }).unwrap(),
      `${approving.name} approved`,
    );
    if (result) {
      setApproving(null);
      setIssued(result);
    }
  };

  const reject = async () => {
    const ok = await run(
      () => rejectJoinRequest({ id: rejecting.id, remark: remark.trim() || null }).unwrap(),
      `${rejecting.id} rejected`,
    );
    if (ok) {
      setRejecting(null);
      setRemark('');
    }
  };

  const columns = [
    { key: 'id', header: 'Request' },
    {
      key: 'name',
      header: 'Applicant',
      render: (r) => (
        <>
          <span className="cell-strong">{r.name}</span>
          <span className="cell-sub">{r.email}</span>
        </>
      ),
      value: (r) => `${r.name} (${r.email})`,
    },
    { key: 'mobile', header: 'Mobile' },
    { key: 'city', header: 'City', value: (r) => [r.city, r.state].filter(Boolean).join(', ') },
    {
      key: 'sponsor',
      header: 'Sponsor / side',
      render: (r) => (
        <>
          <span className="cell-strong">{r.sponsorName}</span>
          <span className="cell-sub">
            {r.sponsorId} · {r.position === 'left' ? 'Left' : 'Right'}
          </span>
        </>
      ),
      value: (r) => `${r.sponsorId} ${r.position}`,
    },
    { key: 'requestedAt', header: 'Requested', value: (r) => formatDateTime(r.requestedAt) },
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
            <Button size="sm" icon={Check} disabled={pending} onClick={() => openApprove(r)}>
              Approve
            </Button>
            <Button size="sm" variant="ghost" icon={X} disabled={pending} onClick={() => setRejecting(r)}>
              Reject
            </Button>
          </div>
        ) : r.memberId ? (
          <Link to={toPath(ROUTES.ADMIN_MEMBER_MANAGE, { memberId: r.memberId })}>{r.memberId}</Link>
        ) : (
          <span className="cell-sub">{r.remark ?? '—'}</span>
        ),
    },
  ];

  const count = (status) => rows.filter((r) => r.status === status).length;

  return (
    <Card
      title="Join requests"
      subtitle="Verify the applicant, then approve to create their account and issue login credentials."
    >
      <DataTable
        columns={columns}
        rows={filter === 'all' ? rows : rows.filter((r) => r.status === filter)}
        loading={loading}
        searchKeys={['id', 'name', 'email', 'mobile', 'sponsorId']}
        searchPlaceholder="Search name, email, mobile or sponsor"
        exportName="join-requests"
        emptyTitle="No join requests"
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
        open={Boolean(approving)}
        title="Approve & issue login"
        onClose={() => setApproving(null)}
        footer={
          <>
            <Button variant="ghost" onClick={() => setApproving(null)}>
              Cancel
            </Button>
            <Button icon={Check} loading={pending} onClick={approve}>
              Create member
            </Button>
          </>
        }
      >
        {approving && (
          <>
            <p className="cell-sub">
              {approving.name} will be placed on the {approving.position} of {approving.sponsorName} (
              {approving.sponsorId}). A Member ID is generated automatically.
            </p>
            <br />
            <CredentialFields
              value={login}
              onChange={(next) => {
                setLogin(next);
                setError('');
              }}
              error={error}
            />
          </>
        )}
      </Modal>

      <Modal
        open={Boolean(rejecting)}
        title="Reject join request"
        onClose={() => setRejecting(null)}
        footer={
          <>
            <Button variant="ghost" onClick={() => setRejecting(null)}>
              Cancel
            </Button>
            <Button variant="danger" icon={X} loading={pending} onClick={reject}>
              Reject request
            </Button>
          </>
        }
      >
        <TextAreaField
          label="Reason (optional)"
          rows={3}
          value={remark}
          onChange={(e) => setRemark(e.target.value)}
        />
      </Modal>

      <Modal
        open={Boolean(issued)}
        title="Member created"
        onClose={() => setIssued(null)}
        footer={<Button onClick={() => setIssued(null)}>Done</Button>}
      >
        {issued && <IssuedCredentials credentials={issued.credentials} name={issued.member.name} />}
      </Modal>
    </Card>
  );
}
