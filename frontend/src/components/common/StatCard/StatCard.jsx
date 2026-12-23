import { Link } from 'react-router';

import cx from '@/utils/cx';

import styles from './StatCard.module.scss';

export default function StatCard({ label, value, icon: IconComponent, hint, tone = 'green', to }) {
  const body = (
    <>
      <div className={styles.top}>
        <span className={styles.label}>{label}</span>
        {IconComponent && (
          <span className={cx(styles.icon, styles[tone])}>
            <IconComponent size={20} aria-hidden="true" />
          </span>
        )}
      </div>
      <strong className={styles.value}>{value}</strong>
      {hint && <span className={styles.hint}>{hint}</span>}
    </>
  );

  return to ? (
    <Link to={to} className={cx(styles.card, styles.link)}>
      {body}
    </Link>
  ) : (
    <div className={styles.card}>{body}</div>
  );
}
