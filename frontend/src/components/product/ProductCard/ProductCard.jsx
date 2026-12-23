import { ShoppingCart, Star } from 'lucide-react';
import { Link } from 'react-router';

import Badge from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import ProductImage from '@/components/product/ProductImage/ProductImage';
import { CATEGORIES } from '@/mocks/company';
import { retailMargin } from '@/mocks/products';
import { formatCurrency } from '@/utils/format';

import styles from './ProductCard.module.scss';

// `to` links to a detail page; `onAdd` shows an add-to-cart button (member shop)
export default function ProductCard({ product, to, onAdd, actionLabel = 'Add to cart' }) {
  const category = CATEGORIES.find((c) => c.id === product.category);
  const outOfStock = product.stock <= 0;
  const title = to ? <Link to={to}>{product.name}</Link> : product.name;

  return (
    <article className={styles.card}>
      <div className={styles.media}>
        <ProductImage product={product} />
        <Badge tone="brand" className={styles.margin}>
          {retailMargin(product)}% retail profit
        </Badge>
      </div>
      <div className={styles.body}>
        <span className={styles.category}>{category?.name}</span>
        <h3 className={styles.name}>{title}</h3>
        <div className={styles.rating}>
          <Star size={14} fill="currentColor" aria-hidden="true" /> {product.rating.toFixed(1)}
          <span className={styles.bv}>{product.bv} BV</span>
        </div>
        <div className={styles.prices}>
          <div>
            <span className={styles.priceLabel}>DP</span>
            <strong>{formatCurrency(product.dp)}</strong>
          </div>
          <div>
            <span className={styles.priceLabel}>MRP</span>
            <s>{formatCurrency(product.mrp)}</s>
          </div>
        </div>
        {onAdd && (
          <Button
            icon={ShoppingCart}
            size="sm"
            fullWidth
            disabled={outOfStock}
            onClick={() => onAdd(product)}
          >
            {outOfStock ? 'Out of stock' : actionLabel}
          </Button>
        )}
      </div>
    </article>
  );
}
