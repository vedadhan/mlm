import { Pencil, Plus } from 'lucide-react';
import { useState } from 'react';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { FormGrid, SelectField, TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import useAsyncAction from '@/hooks/useAsyncAction';
import useRouteHandle from '@/hooks/useRouteHandle';
import { queryState, useGetMastersQuery, useSaveMasterMutation, useToggleMasterMutation } from '@/store/api';

const nameOf = (list, id) => list?.find((item) => item.id === id)?.name ?? '—';

// One config per master. `fields` drive the add/edit form; `parent` fields render as selects.
const MASTERS = {
  banks: {
    title: 'Manage Bank',
    subtitle: 'Company bank accounts shown to members on fund requests. Only active accounts are shown.',
    empty: { bankName: '', accountName: '', accountNumber: '', ifsc: '', branch: '', upi: '' },
    fields: [
      { key: 'bankName', label: 'Bank name', required: true },
      { key: 'accountName', label: 'Account holder name', required: true },
      { key: 'accountNumber', label: 'Account number', required: true, inputMode: 'numeric' },
      { key: 'ifsc', label: 'IFSC code', required: true },
      { key: 'branch', label: 'Branch' },
      { key: 'upi', label: 'UPI ID' },
    ],
    columns: () => [
      {
        key: 'bankName',
        header: 'Bank',
        render: (b) => (
          <>
            <span className="cell-strong">{b.bankName}</span>
            <span className="cell-sub">{b.branch}</span>
          </>
        ),
        value: (b) => b.bankName,
      },
      { key: 'accountName', header: 'Account holder' },
      { key: 'accountNumber', header: 'Account no.' },
      { key: 'ifsc', header: 'IFSC' },
      { key: 'upi', header: 'UPI', value: (b) => b.upi || '—' },
    ],
    search: ['bankName', 'accountNumber', 'ifsc'],
  },
  countries: {
    title: 'Manage Country',
    subtitle: 'Countries members can be registered from.',
    empty: { name: '', code: '' },
    fields: [
      { key: 'name', label: 'Country name', required: true },
      { key: 'code', label: 'Dialling code', placeholder: '+91' },
    ],
    columns: (masters) => [
      {
        key: 'name',
        header: 'Country',
        render: (c) => <span className="cell-strong">{c.name}</span>,
        value: (c) => c.name,
      },
      { key: 'code', header: 'Code' },
      {
        key: 'states',
        header: 'States',
        align: 'right',
        value: (c) => masters.states.filter((st) => st.countryId === c.id).length,
      },
    ],
    search: ['name', 'code'],
  },
  states: {
    title: 'Manage State',
    subtitle: 'States used in member addresses.',
    empty: { name: '', countryId: 'IN' },
    fields: [
      { key: 'countryId', label: 'Country', parent: 'countries', required: true },
      { key: 'name', label: 'State name', required: true },
    ],
    columns: (masters) => [
      {
        key: 'name',
        header: 'State',
        render: (st) => <span className="cell-strong">{st.name}</span>,
        value: (st) => st.name,
      },
      { key: 'countryId', header: 'Country', value: (st) => nameOf(masters.countries, st.countryId) },
      {
        key: 'cities',
        header: 'Cities',
        align: 'right',
        value: (st) => masters.cities.filter((c) => c.stateId === st.id).length,
      },
    ],
    search: ['name'],
  },
  cities: {
    title: 'Manage City',
    subtitle: 'Cities used in member addresses.',
    empty: { name: '', stateId: '' },
    fields: [
      { key: 'stateId', label: 'State', parent: 'states', required: true },
      { key: 'name', label: 'City name', required: true },
    ],
    columns: (masters) => [
      {
        key: 'name',
        header: 'City',
        render: (c) => <span className="cell-strong">{c.name}</span>,
        value: (c) => c.name,
      },
      { key: 'stateId', header: 'State', value: (c) => nameOf(masters.states, c.stateId) },
    ],
    search: ['name'],
  },
};

// Company → Manage Bank / Country / State / City
export default function Masters() {
  const { variant: master } = useRouteHandle();
  const config = MASTERS[master];
  const { data, loading } = queryState(useGetMastersQuery());
  const [saveMaster] = useSaveMasterMutation();
  const [toggleMaster] = useToggleMasterMutation();
  const { run, pending } = useAsyncAction();
  const [editing, setEditing] = useState(null);

  if (!config) {
    return (
      <Card>
        <EmptyState title="Unknown master" text="Pick Bank, Country, State or City from the Company menu." />
      </Card>
    );
  }

  const save = async (event) => {
    event.preventDefault();
    const ok = await run(
      () => saveMaster({ kind: master, values: editing }).unwrap(),
      editing.id ? 'Changes saved' : 'Added',
    );
    if (ok) {
      setEditing(null);
    }
  };

  const toggle = async (item) => {
    await run(
      () => toggleMaster({ kind: master, id: item.id }).unwrap(),
      `${item.name ?? item.bankName} ${item.active ? 'deactivated' : 'activated'}`,
    );
  };

  const columns = [
    ...(data ? config.columns(data) : []),
    {
      key: 'active',
      header: 'Status',
      render: (item) => (
        <Badge tone={item.active ? 'success' : 'neutral'}>{item.active ? 'Active' : 'Inactive'}</Badge>
      ),
      value: (item) => (item.active ? 'Active' : 'Inactive'),
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (item) => (
        <div className="row-actions">
          <Button size="sm" variant="ghost" icon={Pencil} onClick={() => setEditing({ ...item })}>
            Edit
          </Button>
          <Button size="sm" variant="outline" disabled={pending} onClick={() => toggle(item)}>
            {item.active ? 'Deactivate' : 'Activate'}
          </Button>
        </div>
      ),
    },
  ];

  const parentOptions = (kind) =>
    (data?.[kind] ?? [])
      .filter((p) => p.active || p.id === editing?.[kind === 'countries' ? 'countryId' : 'stateId'])
      .map((p) => ({ value: p.id, label: p.name }));

  return (
    <Card
      title={config.title}
      subtitle={config.subtitle}
      actions={
        <Button size="sm" icon={Plus} onClick={() => setEditing({ ...config.empty })}>
          Add new
        </Button>
      }
    >
      <DataTable
        columns={columns}
        rows={data?.[master]}
        loading={loading}
        searchKeys={config.search}
        exportName={master}
        emptyTitle="Nothing added yet"
      />
      <Modal
        open={Boolean(editing)}
        title={`${editing?.id ? 'Edit' : 'Add'} — ${config.title.replace('Manage ', '')}`}
        onClose={() => setEditing(null)}
        footer={
          <>
            <Button variant="ghost" onClick={() => setEditing(null)}>
              Cancel
            </Button>
            <Button type="submit" form="master-form" loading={pending}>
              Save
            </Button>
          </>
        }
      >
        {editing && (
          <form id="master-form" onSubmit={save}>
            <FormGrid columns={config.fields.length > 2 ? 2 : 1}>
              {config.fields.map((field) =>
                field.parent ? (
                  <SelectField
                    key={field.key}
                    label={field.label}
                    value={editing[field.key]}
                    onChange={(e) => setEditing((v) => ({ ...v, [field.key]: e.target.value }))}
                    options={parentOptions(field.parent)}
                    placeholder={`Select ${field.label.toLowerCase()}`}
                    required
                  />
                ) : (
                  <TextField
                    key={field.key}
                    label={field.label}
                    value={editing[field.key] ?? ''}
                    placeholder={field.placeholder}
                    inputMode={field.inputMode}
                    onChange={(e) => setEditing((v) => ({ ...v, [field.key]: e.target.value }))}
                    required={field.required}
                  />
                ),
              )}
            </FormGrid>
          </form>
        )}
      </Modal>
    </Card>
  );
}
