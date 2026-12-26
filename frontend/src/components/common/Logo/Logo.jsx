import { COMPANY } from '@/config/company';
import cx from '@/utils/cx';

import styles from './Logo.module.scss';

export default function Logo({ size = 48, showText = true, light = false, className }) {
  return (
    <span className={cx(styles.logo, light && styles.light, className)}>
      <span className={styles.mark} style={{ width: size, height: size }}>
        <img src={COMPANY.logo} alt={showText ? '' : COMPANY.legalName} width={size} height={size} />
      </span>
      {showText && (
        <span className={styles.text}>
          <span className={styles.name}>AYUVEXA LIFECARE</span>
          <span className={styles.sub}>PRIVATE LIMITED</span>
        </span>
      )}
    </span>
  );
}
