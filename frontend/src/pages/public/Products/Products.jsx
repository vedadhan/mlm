import { Search } from 'lucide-react';
import { useNavigate, useSearchParams } from 'react-router';

import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import ProductCard from '@/components/product/ProductCard/ProductCard';
import PageHero from '@/components/site/PageHero/PageHero';
import { ROUTES, toPath } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useAuth from '@/hooks/useAuth';
import useCart from '@/hooks/useCart';
import useSeo from '@/hooks/useSeo';
import useToast from '@/hooks/useToast';
import usePlan from '@/hooks/usePlan';
import cx from '@/utils/cx';
import { queryState, useGetProductsQuery } from '@/store/api';

import styles from './Products.module.scss';

export default function Products() {
  useSeo(SEO_PAGES[ROUTES.PRODUCTS]);
  const { categories } = usePlan();
  const [params, setParams] = useSearchParams();
  const category = params.get('category') ?? '';
  const q = params.get('q') ?? '';
  const { data: products, loading } = queryState(useGetProductsQuery({ category, q }));
  const { isMember } = useAuth();
  const cart = useCart();
  const toast = useToast();
  const navigate = useNavigate();

  const setFilter = (key, value) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    setParams(next, { replace: true });
  };

  // Members add straight to their cart; visitors are asked to sign in first
  const handleAdd = (product) => {
    if (!isMember) {
      navigate(ROUTES.LOGIN, { state: { from: ROUTES.MEMBER_SHOP } });
      return;
    }
    cart.add(product);
    toast.success(`${product.name} added to cart`);
  };

  return (
    <>
      <PageHero
        title="Our Products"
        text="Ayurvedic health, skin, hair, oral, agriculture and home care — at Distributor Price for members."
      />
      <section className={styles.section}>
        <div className={styles.filters}>
          <div className={styles.chips} role="group" aria-label="Category">
            <button
              type="button"
              className={cx(styles.chip, !category && styles.active)}
              onClick={() => setFilter('category', '')}
            >
              All products
            </button>
            {categories.map((c) => (
              <button
                key={c.id}
                type="button"
                className={cx(styles.chip, category === c.id && styles.active)}
                onClick={() => setFilter('category', c.id)}
              >
                {c.name}
              </button>
            ))}
          </div>
          <label className={styles.search}>
            <Search size={16} aria-hidden="true" />
            <input
              type="search"
              placeholder="Search products"
              aria-label="Search products"
              defaultValue={q}
              onChange={(e) => setFilter('q', e.target.value)}
            />
          </label>
        </div>

        {loading ? (
          <Loader />
        ) : products.length ? (
          <div className={styles.grid}>
            {products.map((product) => (
              <ProductCard
                key={product.id}
                product={product}
                to={toPath(ROUTES.PRODUCT_DETAIL, { productId: product.id })}
                onAdd={handleAdd}
                actionLabel={isMember ? 'Add to cart' : 'Login to order'}
              />
            ))}
          </div>
        ) : (
          <EmptyState title="No products found" text="Try another category or search term." />
        )}
      </section>
    </>
  );
}
