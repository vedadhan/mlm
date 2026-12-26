import { Award, CalendarCheck, Gift } from 'lucide-react';

import Card from '@/components/common/Card/Card';
import Loader from '@/components/common/Loader/Loader';
import ProgressBar from '@/components/common/ProgressBar/ProgressBar';
import StatCard from '@/components/common/StatCard/StatCard';
import RankCard from '@/components/site/RankCard/RankCard';
import useAuth from '@/hooks/useAuth';
import usePlan from '@/hooks/usePlan';
import { formatCurrency, formatNumber } from '@/utils/format';
import { queryState, useGetRankProgressQuery } from '@/store/api';

import styles from './Ranks.module.scss';

const stateFor = (level, currentLevel) =>
  level < currentLevel
    ? 'achieved'
    : level === currentLevel
      ? 'current'
      : level === currentLevel + 1
        ? 'next'
        : 'locked';

export default function Ranks() {
  const { user } = useAuth();
  const { ranks } = usePlan();
  const { data: progress, loading } = queryState(useGetRankProgressQuery(user.id));

  if (loading) return <Loader />;
  const { current, next } = progress;
  const currentLevel = current?.level ?? 0;

  return (
    <>
      <div className="grid-stats">
        <StatCard label="Current rank" value={current?.name ?? 'Unranked'} icon={Award} />
        <StatCard
          label="Monthly maintenance"
          value={current ? (progress.maintained ? 'Achieved' : 'Pending') : '—'}
          hint={current ? `Bonus ${formatCurrency(current.maintBonus)} / month` : 'Achieve a rank first'}
          icon={CalendarCheck}
          tone={progress.maintained ? 'green' : 'gold'}
        />
        <StatCard
          label="Next reward"
          value={next?.gift ?? '—'}
          hint={next ? `+ ${formatCurrency(next.growthBonus)} growth bonus` : 'Top rank reached'}
          icon={Gift}
          tone="blue"
        />
      </div>

      <div className="grid-2">
        {next && (
          <Card
            title={`Promotion to ${next.name}`}
            subtitle="BV since joining, from delivered orders and activations"
          >
            <div className={styles.stack}>
              <ProgressBar label="Self BV" value={progress.selfBv} max={next.selfBv} format={formatNumber} />
              <ProgressBar
                label="Left group BV"
                value={progress.leftBv}
                max={next.promoBv}
                format={formatNumber}
              />
              <ProgressBar
                label="Right group BV"
                value={progress.rightBv}
                max={next.promoBv}
                format={formatNumber}
              />
            </div>
          </Card>
        )}
        {current && (
          <Card
            title={`Maintaining ${current.name}`}
            subtitle="New BV this month, from delivered orders and activations"
          >
            <div className={styles.stack}>
              <ProgressBar
                label="Left group BV"
                value={progress.monthLeftBv}
                max={current.maintBv}
                format={formatNumber}
              />
              <ProgressBar
                label="Right group BV"
                value={progress.monthRightBv}
                max={current.maintBv}
                format={formatNumber}
              />
            </div>
          </Card>
        )}
      </div>

      <Card title="Rank ladder" subtitle="Every level with promotion & maintenance criteria and gifts">
        <div className={styles.grid}>
          {ranks.map((rank) => (
            <RankCard key={rank.level} rank={rank} state={stateFor(rank.level, currentLevel)} />
          ))}
        </div>
      </Card>
    </>
  );
}
