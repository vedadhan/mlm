import { Inbox } from 'lucide-react';

import styles from './EmptyState.module.scss';

export default function EmptyState({ icon: IconComponent = Inbox, title, text, action }) {
  return (
    <div className={styles.empty}>
      <span className={styles.icon}>
        <IconComponent size={26} aria-hidden="true" />
      </span>
      <p className={styles.title}>{title}</p>
      {text && <p className={styles.text}>{text}</p>}
      {action}
    </div>
  );
}
