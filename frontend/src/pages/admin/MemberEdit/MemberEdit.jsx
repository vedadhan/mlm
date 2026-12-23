import { Pencil, Search } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { TextField } from '@/components/common/Form/Form';
import { ROUTES, toPath } from '@/config/constants';
import useMemberLookup from '@/hooks/useMemberLookup';
import { formatDate } from '@/utils/format';
import { queryState, useGetMembersQuery } from '@/store/api';

import styles from './MemberEdit.module.scss';

const manage = (id) => toPath(ROUTES.ADMIN_MEMBER_MANAGE, { memberId: id });

// Member → Edit Member Profile: find a member by ID (or from the list) and open their profile editor
export default function MemberEdit() {
  const navigate = useNavigate();
  const { data, loading } = queryState(useGetMembersQuery());
  const [memberId, setMemberId] = useState('');
  const lookup = useMemberLookup(memberId);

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
    { key: 'email', header: 'Email' },
    { key: 'city', header: 'City' },
    { key: 'joinedAt', header: 'Joined', value: (m) => formatDate(m.joinedAt) },
    {
      key: 'status',
      header: 'Status',
      render: (m) => <StatusBadge status={m.status} />,
      value: (m) => m.status,
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (m) => (
        <Button size="sm" variant="outline" icon={Pencil} to={manage(m.id)}>
          Edit
        </Button>
      ),
    },
  ];

  return (
    <>
      <Card title="Find member" subtitle="Edit profile, bank and nominee details, or reset the login.">
        <form
          className={styles.lookup}
          onSubmit={(e) => {
            e.preventDefault();
            if (lookup.name) navigate(manage(memberId.trim().toUpperCase()));
          }}
        >
          <TextField
            label="Member ID"
            placeholder="e.g. AYU100245"
            value={memberId}
            onChange={(e) => setMemberId(e.target.value)}
            hint={lookup.name}
            error={lookup.error}
          />
          <Button type="submit" icon={Search} disabled={!lookup.name}>
            Open profile
          </Button>
        </form>
      </Card>
      <Card title="All members">
        <DataTable
          columns={columns}
          rows={data}
          loading={loading}
          searchKeys={['name', 'id', 'mobile', 'email', 'city']}
          searchPlaceholder="Search name, ID, mobile or email"
        />
      </Card>
    </>
  );
}
