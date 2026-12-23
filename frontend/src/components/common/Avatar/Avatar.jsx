import { initials } from '@/utils/format';
import cx from '@/utils/cx';

import styles from './Avatar.module.scss';

export default function Avatar({ name, size = 40, muted = false }) {
  return (
    <span
      className={cx(styles.avatar, muted && styles.muted)}
      style={{ width: size, height: size, fontSize: size * 0.38 }}
      aria-hidden="true"
    >
      {initials(name)}
    </span>
  );
}
