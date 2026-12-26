import { Pencil, Plus } from 'lucide-react';
import { useState } from 'react';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { FormGrid, SelectField, TextAreaField, TextField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';
import ProductImage from '@/components/product/ProductImage/ProductImage';
import useAsyncAction from '@/hooks/useAsyncAction';
import usePlan from '@/hooks/usePlan';
import { retailMargin } from '@/utils/pricing';
import { formatCurrency } from '@/utils/format';
import { validate } from '@/utils/validation';
import {
  queryState,
  useGetAdminProductsQuery,
  useSaveProductMutation,
  useToggleProductMutation,
} from '@/store/api';

import styles from './Products.module.scss';

const EMPTY = { name: '', category: '', size: '', mrp: '', dp: '', bv: '', stock: '', description: '' };
const RULES = {
  name: (v) => (!v.trim() ? 'Enter a product name' : ''),
  category: (v) => (!v ? 'Select a category' : ''),
  mrp: (v) => (!(Number(v) > 0) ? 'Enter MRP' : ''),
  dp: (v, all) =>
    !(Number(v) > 0) ? 'Enter DP' : Number(v) > Number(all.mrp) ? 'DP must not exceed MRP' : '',
  bv: (v) => (!(Number(v) >= 0) || v === '' ? 'Enter BV' : ''),
  stock: (v) => (!(Number(v) >= 0) || v === '' ? 'Enter stock' : ''),
};

export default function AdminProducts() {
  const { data, loading } = queryState(useGetAdminProductsQuery());
  const { categories, categoryById } = usePlan();
  const [saveProduct] = useSaveProductMutation();
  const [toggleProduct] = useToggleProductMutation();
  const { run, pending } = useAsyncAction();
  const [editing, setEditing] = useState(null);
  const [errors, setErrors] = useState({});

  const open = (product) => {
    setErrors({});
    setEditing(product ? { ...product } : { ...EMPTY });
  };

  const update = (field) => (e) => {
    setEditing((p) => ({ ...p, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const save = async () => {
    const found = validate(editing, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    const ok = await run(
      () => saveProduct(editing).unwrap(),
      editing.id ? 'Product updated' : 'Product added',
    );
    if (ok) {
      setEditing(null);
    }
  };

  const toggle = async (product) => {
    await run(
      () => toggleProduct(product.id).unwrap(),
      `${product.name} ${product.isActive ? 'hidden from shop' : 'published'}`,
    );
  };

  const columns = [
    {
      key: 'name',
      header: 'Product',
      render: (p) => (
        <div className={styles.product}>
          <ProductImage product={p} size="sm" />
          <span>
            <span className="cell-strong">{p.name}</span>
            <span className="cell-sub">
              {p.id} · {p.size}
            </span>
          </span>
        </div>
      ),
      value: (p) => p.name,
    },
    { key: 'category', header: 'Category', value: (p) => categoryById(p.category)?.name },
    { key: 'mrp', header: 'MRP', align: 'right', value: (p) => formatCurrency(p.mrp) },
    { key: 'dp', header: 'DP', align: 'right', value: (p) => formatCurrency(p.dp) },
    { key: 'margin', header: 'Margin', align: 'right', value: (p) => `${retailMargin(p)}%` },
    { key: 'bv', header: 'BV', align: 'right' },
    {
      key: 'stock',
      header: 'Stock',
      align: 'right',
      render: (p) => (p.stock > 0 ? p.stock : <Badge tone="danger">Out</Badge>),
      value: (p) => p.stock,
    },
    {
      key: 'isActive',
      header: 'Visibility',
      render: (p) => (
        <Badge tone={p.isActive ? 'success' : 'neutral'}>{p.isActive ? 'Published' : 'Hidden'}</Badge>
      ),
      value: (p) => (p.isActive ? 'Published' : 'Hidden'),
    },
    {
      key: 'actions',
      header: '',
      export: false,
      render: (p) => (
        <div className="row-actions">
          <Button size="sm" variant="ghost" icon={Pencil} onClick={() => open(p)}>
            Edit
          </Button>
          <Button size="sm" variant="ghost" disabled={pending} onClick={() => toggle(p)}>
            {p.isActive ? 'Hide' : 'Publish'}
          </Button>
        </div>
      ),
    },
  ];

  return (
    <Card
      title="Product catalogue"
      subtitle="MRP, Distributor Price and Business Volume for every product"
      actions={
        <Button icon={Plus} size="sm" onClick={() => open(null)}>
          Add product
        </Button>
      }
    >
      <DataTable
        columns={columns}
        rows={data}
        loading={loading}
        searchKeys={['name', 'id']}
        exportName="products"
      />
      <Modal
        open={Boolean(editing)}
        title={editing?.id ? 'Edit product' : 'Add product'}
        onClose={() => setEditing(null)}
        size="lg"
        footer={
          <>
            <Button variant="ghost" onClick={() => setEditing(null)}>
              Cancel
            </Button>
            <Button loading={pending} onClick={save}>
              Save product
            </Button>
          </>
        }
      >
        {editing && (
          <div className={styles.form}>
            <FormGrid columns={2}>
              <TextField
                label="Product name"
                value={editing.name}
                onChange={update('name')}
                error={errors.name}
                required
              />
              <SelectField
                label="Category"
                placeholder="Select category"
                options={categories.map((c) => ({ value: c.id, label: c.name }))}
                value={editing.category}
                onChange={update('category')}
                error={errors.category}
                required
              />
            </FormGrid>
            <FormGrid columns={3}>
              <TextField
                label="Pack size"
                placeholder="e.g. 200 ml"
                value={editing.size}
                onChange={update('size')}
              />
              <TextField
                label="MRP (₹)"
                type="number"
                value={editing.mrp}
                onChange={update('mrp')}
                error={errors.mrp}
              />
              <TextField
                label="DP (₹)"
                type="number"
                value={editing.dp}
                onChange={update('dp')}
                error={errors.dp}
              />
              <TextField
                label="BV"
                type="number"
                value={editing.bv}
                onChange={update('bv')}
                error={errors.bv}
              />
              <TextField
                label="Stock"
                type="number"
                value={editing.stock}
                onChange={update('stock')}
                error={errors.stock}
              />
            </FormGrid>
            <TextAreaField
              label="Description"
              value={editing.description}
              onChange={update('description')}
              rows={3}
            />
          </div>
        )}
      </Modal>
    </Card>
  );
}
