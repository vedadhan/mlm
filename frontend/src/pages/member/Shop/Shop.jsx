import { Search, ShoppingCart } from 'lucide-react';
import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import Tabs from '@/components/common/Tabs/Tabs';
import ProductCard from '@/components/product/ProductCard/ProductCard';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useCart from '@/hooks/useCart';
import useToast from '@/hooks/useToast';
import { CATEGORIES } from '@/mocks/company';
import shopService from '@/services/shopService';
import { formatCurrency, formatNumber } from '@/utils/format';

import styles from './Shop.module.scss';

export default function Shop() {
  const [category, setCategory] = useState('');
  const [q, setQ] = useState('');
  const { data: products, loading } = useApi(() => shopService.getProducts({ category, q }), [category, q]);
  const cart = useCart();
  const toast = useToast();

  const add = (product) => {
    cart.add(product);
    toast.success(`${product.name} added to cart`);
  };

  return (
    <>
      <div className={styles.toolbar}>
        <Tabs
          value={category}
          onChange={setCategory}
          label="Category"
          tabs={[{ id: '', label: 'All' }, ...CATEGORIES.map((c) => ({ id: c.id, label: c.name }))]}
        />
        <label className={styles.search}>
          <Search size={16} aria-hidden="true" />
          <input
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Search products"
            aria-label="Search products"
          />
        </label>
      </div>

      {loading ? (
        <Loader />
      ) : products.length ? (
        <div className={styles.grid}>
          {products.map((product) => (
            <ProductCard key={product.id} product={product} onAdd={add} />
          ))}
        </div>
      ) : (
        <EmptyState title="No products found" text="Try another category or search term." />
      )}

      {cart.count > 0 && (
        <div className={styles.cartBar} role="status">
          <span>
            <strong>{cart.count} items</strong> · {formatCurrency(cart.totals.dp)} ·{' '}
            {formatNumber(cart.totals.bv)} BV
          </span>
          <Button to={ROUTES.MEMBER_CART} variant="light" icon={ShoppingCart}>
            View cart & checkout
          </Button>
        </div>
      )}
    </>
  );
}
