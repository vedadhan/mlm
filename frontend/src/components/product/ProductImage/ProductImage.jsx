import Icon from '@/components/common/Icon/Icon';
import usePlan from '@/hooks/usePlan';
import cx from '@/utils/cx';

import styles from './ProductImage.module.scss';

// The product's photo, or artwork tinted by category if it has none
export default function ProductImage({ product, size = 'md', className }) {
  const category = usePlan().categoryById(product.category);
  return (
    <div
      className={cx(styles.image, styles[size], className)}
      style={{ '--tone': category?.tone ?? '#438f28' }}
      role="img"
      aria-label={product.name}
    >
      {product.imageUrl ? (
        <img className={styles.photo} src={product.imageUrl} alt="" loading="lazy" />
      ) : (
        <span className={styles.glyph}>
          <Icon name={category?.icon} size={size === 'sm' ? 22 : 44} strokeWidth={1.5} />
        </span>
      )}
      {size !== 'sm' && <span className={styles.size}>{product.size}</span>}
    </div>
  );
}
