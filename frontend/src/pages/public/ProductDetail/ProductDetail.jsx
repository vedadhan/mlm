import { ArrowLeft, Minus, Plus, ShoppingCart, Star } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import ProductImage from '@/components/product/ProductImage/ProductImage';
import { COMPANY } from '@/config/company';
import { ROUTES, toPath } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useCart from '@/hooks/useCart';
import useSeo from '@/hooks/useSeo';
import useToast from '@/hooks/useToast';
import usePlan from '@/hooks/usePlan';
import { retailMargin } from '@/utils/pricing';
import { formatCurrency } from '@/utils/format';
import { queryState, useGetProductQuery } from '@/store/api';

import styles from './ProductDetail.module.scss';

export default function ProductDetail() {
  const { productId } = useParams();
  const { data: product, loading, error } = queryState(useGetProductQuery(productId));
  const [qty, setQty] = useState(1);
  const { isMember } = useAuth();
  const { categoryById } = usePlan();
  const cart = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  useSeo({
    title: `${product?.name ?? 'Product'} | ${COMPANY.name}`,
    description: product?.description,
    // A product that does not exist is kept out of search results
    path: error?.status === 404 ? undefined : toPath(ROUTES.PRODUCT_DETAIL, { productId }),
  });

  if (loading) return <Loader />;
  if (error) {
    return (
      <div className={styles.page}>
        <EmptyState
          title="Product not found"
          text="It may have been removed from the catalogue."
          action={<Button to={ROUTES.PRODUCTS}>Browse products</Button>}
        />
      </div>
    );
  }

  const category = categoryById(product.category);
  const outOfStock = product.stock <= 0;

  const handleAdd = () => {
    if (!isMember) {
      navigate(ROUTES.LOGIN, { state: { from: ROUTES.MEMBER_SHOP } });
      return;
    }
    cart.add(product, qty);
    toast.success(`${qty} × ${product.name} added to cart`);
  };

  return (
    <div className={styles.page}>
      <Link to={ROUTES.PRODUCTS} className={styles.back}>
        <ArrowLeft size={16} aria-hidden="true" /> All products
      </Link>
      <div className={styles.layout}>
        <ProductImage product={product} size="lg" />
        <div className={styles.info}>
          <span className={styles.category}>{category?.name}</span>
          <h1>{product.name}</h1>
          <div className={styles.meta}>
            <span className={styles.rating}>
              <Star size={16} fill="currentColor" aria-hidden="true" /> {product.rating.toFixed(1)}
            </span>
            <span>{product.size}</span>
            {outOfStock ? <Badge tone="danger">Out of stock</Badge> : <Badge tone="success">In stock</Badge>}
          </div>
          <p className={styles.description}>{product.description}</p>

          <dl className={styles.prices}>
            <div>
              <dt>Distributor Price (DP)</dt>
              <dd className={styles.dp}>{formatCurrency(product.dp)}</dd>
            </div>
            <div>
              <dt>MRP</dt>
              <dd>
                <s>{formatCurrency(product.mrp)}</s>
              </dd>
            </div>
            <div>
              <dt>Business Volume</dt>
              <dd>{product.bv} BV</dd>
            </div>
            <div>
              <dt>Retail profit</dt>
              <dd>
                {formatCurrency(product.mrp - product.dp)} ({retailMargin(product)}%)
              </dd>
            </div>
          </dl>

          <div className={styles.buy}>
            <div className={styles.qty} role="group" aria-label="Quantity">
              <button type="button" onClick={() => setQty((q) => Math.max(1, q - 1))} aria-label="Decrease">
                <Minus size={16} />
              </button>
              <span aria-live="polite">{qty}</span>
              <button type="button" onClick={() => setQty((q) => q + 1)} aria-label="Increase">
                <Plus size={16} />
              </button>
            </div>
            <Button size="lg" icon={ShoppingCart} onClick={handleAdd} disabled={outOfStock}>
              {isMember ? 'Add to cart' : 'Login to order'}
            </Button>
          </div>
          <p className={styles.note}>
            Members buy at DP and can resell at MRP — the difference is your retail profit.
          </p>
        </div>
      </div>
    </div>
  );
}
