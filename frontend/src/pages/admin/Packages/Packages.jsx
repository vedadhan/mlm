import { Pencil, Plus, Trash2 } from 'lucide-react';
import { useState } from 'react';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { CheckboxField, FormGrid, SelectField, TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import useAsyncAction from '@/hooks/useAsyncAction';
import { formatCurrency, formatNumber } from '@/utils/format';
import { validate } from '@/utils/validation';
import {
  queryState,
  useGetAdminProductsQuery,
  useGetPackagesQuery,
  useSavePackageMutation,
} from '@/store/api';

import styles from './Packages.module.scss';

const EMPTY = {
  name: '',
  amount: '',
  bv: '',
  pv: 0,
  directBonus: 0,
  weeklyCap: 0,
  active: true,
  items: [],
};
const notNegative = (v) => (v === '' || !(Number(v) >= 0) ? 'Enter 0 or more' : '');
const RULES = {
  name: (v) => (!v.trim() ? 'Enter a name' : ''),
  amount: (v) => (!(Number(v) > 0) ? 'Enter the price' : ''),
  bv: notNegative,
  pv: notNegative,
  directBonus: (v, all) =>
    notNegative(v) || (Number(v) > Number(all.amount) ? 'More than the package costs' : ''),
  weeklyCap: notNegative,
  items: (v) =>
    v.some((i) => !i.productId || !(Number(i.qty) >= 1 && Number(i.qty) <= 99))
      ? 'Choose a product and a quantity from 1 to 99 on every line'
      : new Set(v.map((i) => i.productId)).size < v.length
        ? 'Each product can be added once'
        : '',
};

const FIELDS = [
  { key: 'amount', label: 'Price', prefix: '₹' },
  { key: 'bv', label: 'BV' },
  { key: 'pv', label: 'PV' },
  { key: 'directBonus', label: 'Direct referral bonus', prefix: '₹', hint: '0 = percentage of the BV' },
  { key: 'weeklyCap', label: 'Weekly matching cap', prefix: '₹', hint: '0 = the general cap' },
];

const contents = (p) => p.items.map((i) => `${i.qty} × ${i.name}`).join(', ') || 'Not set';

const COLUMNS = [
  {
    key: 'name',
    header: 'Package',
    render: (p) => <span className="cell-strong">{p.name}</span>,
    value: (p) => p.name,
  },
  { key: 'amount', header: 'Price', align: 'right', value: (p) => formatCurrency(p.amount) },
  { key: 'bv', header: 'BV', align: 'right', value: (p) => formatNumber(p.bv) },
  { key: 'pv', header: 'PV', align: 'right', value: (p) => formatNumber(p.pv) },
  {
    key: 'directBonus',
    header: 'Direct bonus',
    align: 'right',
    value: (p) => (p.directBonus > 0 ? formatCurrency(p.directBonus) : '% of BV'),
  },
  {
    key: 'weeklyCap',
    header: 'Weekly cap',
    align: 'right',
    value: (p) => (p.weeklyCap > 0 ? formatCurrency(p.weeklyCap) : 'General'),
  },
  {
    key: 'items',
    header: 'Contents',
    render: (p) => <span className="cell-wrap">{contents(p)}</span>,
    value: contents,
  },
  {
    key: 'active',
    header: 'Status',
    render: (p) => <Badge tone={p.active ? 'success' : 'neutral'}>{p.active ? 'On sale' : 'Hidden'}</Badge>,
    value: (p) => (p.active ? 'On sale' : 'Hidden'),
  },
];

// Company → Joining Packages: price, volume, bonus and cap of each package, and what its kit contains
export default function AdminPackages() {
  const { data, loading } = queryState(useGetPackagesQuery());
  const { data: products } = queryState(useGetAdminProductsQuery());
  const [savePackage] = useSavePackageMutation();
  const { run, pending } = useAsyncAction();
  const [editing, setEditing] = useState(null);
  const [errors, setErrors] = useState({});

  const open = (pkg) => {
    setErrors({});
    setEditing(structuredClone(pkg));
  };
  const change = (key, value) => {
    setEditing((p) => ({ ...p, [key]: value }));
    setErrors((e) => ({ ...e, [key]: undefined }));
  };
  const changeItem = (index, values) =>
    change(
      'items',
      editing.items.map((item, i) => (i === index ? { ...item, ...values } : item)),
    );

  const save = async () => {
    const found = validate(editing, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    const values = {
      id: editing.id,
      name: editing.name.trim(),
      active: editing.active,
      ...Object.fromEntries(FIELDS.map(({ key }) => [key, Number(editing[key])])),
      items: editing.items.map((i) => ({ productId: i.productId, qty: Number(i.qty) })),
    };
    const ok = await run(
      () => savePackage(values).unwrap(),
      editing.id ? 'Package updated' : 'Package added',
    );
    if (ok) setEditing(null);
  };

  const columns = [
    ...COLUMNS,
    {
      key: 'actions',
      header: '',
      export: false,
      render: (p) => (
        <Button size="sm" variant="ghost" icon={Pencil} onClick={() => open(p)}>
          Edit
        </Button>
      ),
    },
  ];
  const productOptions = (products ?? []).map((p) => ({
    value: p.id,
    label: `${p.name} (${p.stock} in stock)`,
  }));

  return (
    <Card
      title="Joining packages"
      subtitle="Changes apply to new activations only. The contents are taken from stock when an ID is activated."
      actions={
        <Button size="sm" icon={Plus} onClick={() => open(EMPTY)}>
          Add package
        </Button>
      }
    >
      <DataTable
        columns={columns}
        rows={data}
        loading={loading}
        searchKeys={['name']}
        exportName="joining-packages"
      />
      <Modal
        open={Boolean(editing)}
        title={editing?.id ? 'Edit package' : 'Add package'}
        onClose={() => setEditing(null)}
        size="lg"
        footer={
          <>
            <Button variant="ghost" onClick={() => setEditing(null)}>
              Cancel
            </Button>
            <Button loading={pending} onClick={save}>
              Save package
            </Button>
          </>
        }
      >
        {editing && (
          <div className={styles.form}>
            <FormGrid columns={2}>
              <TextField
                label="Package name"
                value={editing.name}
                onChange={(e) => change('name', e.target.value)}
                error={errors.name}
                required
              />
              {FIELDS.map(({ key, ...field }) => (
                <TextField
                  key={key}
                  type="number"
                  min={0}
                  value={editing[key]}
                  onChange={(e) => change(key, e.target.value)}
                  error={errors[key]}
                  required
                  {...field}
                />
              ))}
            </FormGrid>

            <div className={styles.items}>
              <strong>Contents of the kit</strong>
              {editing.items.map((item, index) => (
                // Lines have no identity of their own, and an empty one has no product yet
                <div key={index} className={styles.item}>
                  <SelectField
                    label="Product"
                    value={item.productId}
                    onChange={(e) => changeItem(index, { productId: e.target.value })}
                    options={productOptions}
                    placeholder="Select a product"
                  />
                  <TextField
                    label="Quantity"
                    type="number"
                    min={1}
                    max={99}
                    value={item.qty}
                    onChange={(e) => changeItem(index, { qty: e.target.value })}
                  />
                  <Button
                    variant="ghost"
                    icon={Trash2}
                    onClick={() =>
                      change(
                        'items',
                        editing.items.filter((_, i) => i !== index),
                      )
                    }
                  >
                    Remove
                  </Button>
                </div>
              ))}
              {errors.items && (
                <span className="amount-debit" role="alert">
                  {errors.items}
                </span>
              )}
              <div>
                <Button
                  size="sm"
                  variant="outline"
                  icon={Plus}
                  onClick={() => change('items', [...editing.items, { productId: '', qty: 1 }])}
                >
                  Add product
                </Button>
              </div>
            </div>

            <CheckboxField
              label="On sale"
              checked={editing.active}
              onChange={(e) => change('active', e.target.checked)}
            />
          </div>
        )}
      </Modal>
    </Card>
  );
}
