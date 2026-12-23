import styles from './PageHeader.module.scss';

// Gradient banner used at the top of panel pages (matches the dashboard mockups)
export default function PageHeader({ eyebrow, title, subtitle, actions, children }) {
  return (
    <section className={styles.banner}>
      <div className={styles.text}>
        {eyebrow && <span className={styles.eyebrow}>{eyebrow}</span>}
        <h1 className={styles.title}>{title}</h1>
        {subtitle && <p className={styles.subtitle}>{subtitle}</p>}
      </div>
      {children}
      {actions && <div className={styles.actions}>{actions}</div>}
    </section>
  );
}
