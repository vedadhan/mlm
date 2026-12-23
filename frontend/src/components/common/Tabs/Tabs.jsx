import cx from '@/utils/cx';

import styles from './Tabs.module.scss';

// Filter-style tabs: tabs = [{ id, label, count? }]
export default function Tabs({ tabs, value, onChange, label = 'Filter' }) {
  return (
    <div className={styles.tabs} role="tablist" aria-label={label}>
      {tabs.map((tab) => (
        <button
          key={tab.id}
          type="button"
          role="tab"
          aria-selected={value === tab.id}
          className={cx(styles.tab, value === tab.id && styles.active)}
          onClick={() => onChange(tab.id)}
        >
          {tab.label}
          {tab.count !== undefined && <span className={styles.count}>{tab.count}</span>}
        </button>
      ))}
    </div>
  );
}
