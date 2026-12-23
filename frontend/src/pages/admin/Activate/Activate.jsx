import { Zap } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { SelectField, TextField } from '@/components/common/Form/Form';
import useAsyncAction from '@/hooks/useAsyncAction';
import useMemberLookup from '@/hooks/useMemberLookup';
import { ACTIVATION_PACKAGES, packageById } from '@/mocks/company';
import { formatCurrency, formatDate, formatNumber } from '@/utils/format';
import { queryState, useActivateMemberMutation, useGetMembersQuery } from '@/store/api';

import styles from './Activate.module.scss';

const MODES = ['Admin', 'Cash', 'UPI', 'Bank Transfer'];
const EMPTY = { memberId: '', packageId: ACTIVATION_PACKAGES[0].id, mode: MODES[0] };

// Activation → Activate Member: top up a free (inactive) ID with a joining kit
export default function Activate() {
  const members = queryState(useGetMembersQuery());
  const [activateMember] = useActivateMemberMutation();
  const { run, pending } = useAsyncAction();
  const [form, setForm] = useState(EMPTY);
  const lookup = useMemberLookup(form.memberId);
  const inactive = (members.data ?? []).filter((m) => m.status !== 'active');
  const pkg = packageById(form.packageId);

  const update = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }));

  const activate = async (memberId) => {
    const result = await run(
      () => activateMember({ memberId, packageId: form.packageId, mode: form.mode }).unwrap(),
      `${memberId.toUpperCase()} activated with ${pkg.name}`,
    );
    if (result) {
      setForm(EMPTY);
    }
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
    { key: 'sponsorId', header: 'Sponsor' },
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
        <Button
          size="sm"
          variant="outline"
          icon={Zap}
          onClick={() => setForm((f) => ({ ...f, memberId: m.id }))}
        >
          Select
        </Button>
      ),
    },
  ];

  return (
    <>
      <div className="grid-main-side">
        <Card title="Activate member ID" subtitle="Credits the package BV to the member and their upline.">
          <form
            className={styles.form}
            onSubmit={(e) => {
              e.preventDefault();
              activate(form.memberId);
            }}
          >
            <TextField
              label="Member ID"
              placeholder="e.g. AYU100300"
              value={form.memberId}
              onChange={update('memberId')}
              hint={lookup.name}
              error={lookup.error}
              required
            />
            <SelectField
              label="Package"
              value={form.packageId}
              onChange={update('packageId')}
              options={ACTIVATION_PACKAGES.map((p) => ({
                value: p.id,
                label: `${p.name} — ${formatCurrency(p.amount)} (${formatNumber(p.bv)} BV)`,
              }))}
            />
            <SelectField
              label="Payment mode"
              value={form.mode}
              onChange={update('mode')}
              options={MODES.map((m) => ({ value: m, label: m }))}
            />
            <Button type="submit" icon={Zap} loading={pending} disabled={!lookup.name}>
              Activate ID
            </Button>
          </form>
        </Card>
        <Card title="Packages">
          <ul className={styles.packages}>
            {ACTIVATION_PACKAGES.map((p) => (
              <li key={p.id} data-selected={p.id === form.packageId || undefined}>
                <strong>{p.name}</strong>
                <span>
                  {formatCurrency(p.amount)} · {formatNumber(p.bv)} BV
                </span>
              </li>
            ))}
          </ul>
        </Card>
      </div>

      <Card title="Free (inactive) IDs" subtitle={`${inactive.length} members waiting for activation`}>
        <DataTable
          columns={columns}
          rows={inactive}
          loading={members.loading}
          searchKeys={['name', 'id', 'mobile', 'sponsorId']}
          exportName="inactive-members"
          emptyTitle="Every member is active"
        />
      </Card>
    </>
  );
}
