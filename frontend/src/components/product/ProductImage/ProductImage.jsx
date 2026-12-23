import Icon from '@/components/common/Icon/Icon';
import { CATEGORIES } from '@/mocks/company';
import cx from '@/utils/cx';

import styles from './ProductImage.module.scss';

// Placeholder artwork tinted by category until real product photos are available
export default function ProductImage({ product, size = 'md', className }) {
  const category = CATEGORIES.find((c) => c.id === product.category);
  return (
    <div
      className={cx(styles.image, styles[size], className)}
      style={{ '--tone': category?.tone ?? '#438f28' }}
      role="img"
      aria-label={product.name}
    >
      <span className={styles.glyph}>
        <Icon name={category?.icon} size={size === 'sm' ? 22 : 44} strokeWidth={1.5} />
      </span>
      {size !== 'sm' && <span className={styles.size}>{product.size}</span>}
    </div>
  );
}
