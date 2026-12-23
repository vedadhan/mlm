import cx from '@/utils/cx';

import styles from './SectionHeading.module.scss';

export default function SectionHeading({ eyebrow, title, text, align = 'center', light = false }) {
  return (
    <div className={cx(styles.heading, styles[align], light && styles.light)}>
      {eyebrow && <span className={styles.eyebrow}>{eyebrow}</span>}
      <h2 className={styles.title}>{title}</h2>
      {text && <p className={styles.text}>{text}</p>}
    </div>
  );
}
