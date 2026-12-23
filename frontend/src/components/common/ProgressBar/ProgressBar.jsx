import { percent } from '@/utils/format';

import styles from './ProgressBar.module.scss';

// Progress towards a target: label on the left, "value / max" on the right.
export default function ProgressBar({ label, value, max, format = (v) => v }) {
  const pct = percent(value, max);
  return (
    <div className={styles.progress}>
      <div className={styles.meta}>
        <span className={styles.label}>{label}</span>
        <span className={styles.value}>
          {format(Math.min(value, max))} / {format(max)}
        </span>
      </div>
      <div
        className={styles.track}
        role="progressbar"
        aria-label={label}
        aria-valuenow={pct}
        aria-valuemin={0}
        aria-valuemax={100}
      >
        <span className={styles.fill} style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
}
