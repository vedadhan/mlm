import { formatNumber, percent } from '@/utils/format';

import styles from './SplitMeter.module.scss';

// Two-part comparison (e.g. left vs right leg). Both parts are always labeled with name + value.
export default function SplitMeter({ left, right, format = formatNumber }) {
  const total = left.value + right.value;
  const leftPct = total ? percent(left.value, total) : 50;

  return (
    <div className={styles.meter}>
      <div className={styles.legend}>
        <span>
          <i className={styles.swatchLeft} aria-hidden="true" />
          {left.label}
          <strong>{format(left.value)}</strong>
        </span>
        <span>
          <i className={styles.swatchRight} aria-hidden="true" />
          {right.label}
          <strong>{format(right.value)}</strong>
        </span>
      </div>
      <div
        className={styles.track}
        role="img"
        aria-label={`${left.label} ${format(left.value)}, ${right.label} ${format(right.value)}`}
      >
        <span className={styles.left} style={{ width: `${leftPct}%` }} />
        <span className={styles.right} style={{ width: `${100 - leftPct}%` }} />
      </div>
    </div>
  );
}
