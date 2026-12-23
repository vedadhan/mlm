import cx from '@/utils/cx';

import styles from './Card.module.scss';

export default function Card({
  title,
  subtitle,
  actions,
  children,
  className,
  bodyClassName,
  flush = false,
}) {
  return (
    <section className={cx(styles.card, className)}>
      {(title || actions) && (
        <header className={styles.header}>
          <div>
            {title && <h2 className={styles.title}>{title}</h2>}
            {subtitle && <p className={styles.subtitle}>{subtitle}</p>}
          </div>
          {actions && <div className={styles.actions}>{actions}</div>}
        </header>
      )}
      <div className={cx(!flush && styles.body, bodyClassName)}>{children}</div>
    </section>
  );
}
