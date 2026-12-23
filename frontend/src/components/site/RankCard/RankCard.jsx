import { Gift, Lock } from 'lucide-react';

import Badge from '@/components/common/Badge/Badge';
import Icon from '@/components/common/Icon/Icon';
import cx from '@/utils/cx';
import { formatIndianShort, formatNumber } from '@/utils/format';

import styles from './RankCard.module.scss';

// One rank from the plan: promotion + maintenance criteria and the gift.
// `state` = 'achieved' | 'current' | 'next' | 'locked' (member view) or undefined (public view)
export default function RankCard({ rank, state }) {
  return (
    <article className={cx(styles.card, state && styles[state])}>
      <header className={styles.header}>
        <span className={styles.level}>Level {rank.level}</span>
        {state === 'achieved' && <Badge tone="success">Achieved</Badge>}
        {state === 'current' && <Badge tone="brand">Current rank</Badge>}
        {state === 'next' && <Badge tone="info">Next target</Badge>}
        {state === 'locked' && <Lock size={16} className={styles.lock} aria-label="Locked" />}
      </header>
      <h3 className={styles.name}>{rank.name}</h3>
      {rank.qualifyDp && (
        <p className={styles.qualify}>
          Self repurchase {formatNumber(rank.qualifyDp)} DP = {rank.name} qualified
        </p>
      )}

      <div className={styles.block}>
        <span className={styles.blockTitle}>Promotion criteria</span>
        <dl className={styles.grid}>
          <div>
            <dt>Self BV</dt>
            <dd>{formatNumber(rank.selfBv)}</dd>
          </div>
          <div>
            <dt>Left BV</dt>
            <dd>{formatIndianShort(rank.promoBv)}</dd>
          </div>
          <div>
            <dt>Right BV</dt>
            <dd>{formatIndianShort(rank.promoBv)}</dd>
          </div>
          <div>
            <dt>Growth bonus</dt>
            <dd>₹{formatIndianShort(rank.growthBonus)}</dd>
          </div>
        </dl>
      </div>

      <div className={cx(styles.block, styles.maint)}>
        <span className={styles.blockTitle}>Maintenance criteria (monthly)</span>
        <dl className={styles.grid}>
          <div>
            <dt>Left BV</dt>
            <dd>{formatIndianShort(rank.maintBv)}</dd>
          </div>
          <div>
            <dt>Right BV</dt>
            <dd>{formatIndianShort(rank.maintBv)}</dd>
          </div>
          <div>
            <dt>Growth bonus</dt>
            <dd>₹{formatIndianShort(rank.maintBonus)}</dd>
          </div>
        </dl>
      </div>

      <footer className={styles.gift}>
        <span className={styles.giftIcon}>
          <Icon name={rank.giftIcon} size={20} />
        </span>
        <span>
          <small>
            <Gift size={12} aria-hidden="true" /> Gift
          </small>
          <strong>{rank.gift}</strong>
        </span>
      </footer>
    </article>
  );
}
