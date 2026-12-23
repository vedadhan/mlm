import { ArrowRight, IndianRupee, UserCheck, Users, Wallet } from 'lucide-react';
import { Link } from 'react-router';

import BarChart from '@/components/charts/BarChart/BarChart';
import SplitMeter from '@/components/charts/SplitMeter/SplitMeter';
import Avatar from '@/components/common/Avatar/Avatar';
import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import ProgressBar from '@/components/common/ProgressBar/ProgressBar';
import StatCard from '@/components/common/StatCard/StatCard';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import useAuth from '@/hooks/useAuth';
import { INCENTIVE_TYPES } from '@/mocks/company';
import memberService from '@/services/memberService';
import { formatCurrency, formatDate, formatNumber } from '@/utils/format';

import styles from './Dashboard.module.scss';

const incomeName = (type) => INCENTIVE_TYPES.find((t) => t.id === type)?.name ?? type;

export default function Dashboard() {
  const { user } = useAuth();
  const { data, loading } = useApi(() => memberService.getDashboard(user.id), [user.id]);

  if (loading) return <Loader />;

  const { member, team, bv, rank, canViewIncome } = data;
  const firstName = member.name.split(' ')[0];

  return (
    <>
      <PageHeader
        eyebrow="Welcome back"
        title={`Hello, ${firstName}!`}
        subtitle="Here is your business overview at a glance."
        actions={
          <>
            <Button to={ROUTES.MEMBER_SHOP} variant="light">
              Order products
            </Button>
          </>
        }
      >
        <div className={styles.idCard}>
          <span>Member ID</span>
          <strong>{member.id}</strong>
          <span>
            {rank.current ? rank.current.name : 'No rank yet'} ·{' '}
            {member.status === 'active' ? 'Active' : 'Inactive'}
          </span>
        </div>
      </PageHeader>

      {member.status !== 'active' && (
        <div className={styles.notice} role="status">
          Your ID is inactive. Make your first product purchase to activate your account and start earning.
          <Link to={ROUTES.MEMBER_SHOP}>Order now →</Link>
        </div>
      )}

      <div className="grid-stats">
        {canViewIncome && (
          <StatCard
            label="Total earnings"
            value={formatCurrency(data.totalEarnings)}
            hint={`${formatCurrency(data.unpaidEarnings)} unpaid this week`}
            icon={IndianRupee}
            to={ROUTES.MEMBER_INCOME_REPORT}
          />
        )}
        <StatCard
          label="Wallet balance"
          value={formatCurrency(data.walletBalance)}
          hint="Available to withdraw"
          icon={Wallet}
          tone="gold"
          to={ROUTES.MEMBER_WALLET}
        />
        <StatCard
          label="Total team"
          value={formatNumber(team.total)}
          hint={`${team.active} active · ${team.inactive} inactive`}
          icon={Users}
          tone="blue"
          to={ROUTES.MEMBER_ALL_DOWNLINE}
        />
        <StatCard
          label="Direct referrals"
          value={formatNumber(team.direct)}
          hint="Sponsored by you"
          icon={UserCheck}
          to={ROUTES.MEMBER_DIRECT_TEAM}
        />
      </div>

      <div className="grid-main-side">
        {canViewIncome ? (
          <Card title="Income overview" subtitle="Net income credited per month (last 6 months)">
            <BarChart data={data.incomeSeries} format={formatCurrency} title="Monthly net income" />
          </Card>
        ) : (
          <Card title="Income overview">
            <EmptyState
              title="Payout view disabled"
              text="Income details for your account have been hidden by the administrator. Contact support for help."
            />
          </Card>
        )}

        <Card title="Team overview" actions={<Link to={ROUTES.MEMBER_GENEALOGY}>View tree</Link>}>
          <div className={styles.teamTotal}>
            <strong>{team.total}</strong>
            <span>team members</span>
          </div>
          <div className={styles.stack}>
            <SplitMeter
              left={{ label: 'Left team', value: team.left }}
              right={{ label: 'Right team', value: team.right }}
            />
            <SplitMeter
              left={{ label: 'Left BV', value: bv.left }}
              right={{ label: 'Right BV', value: bv.right }}
            />
          </div>
          <dl className={styles.bvList}>
            <div>
              <dt>Self BV</dt>
              <dd>{formatNumber(bv.self)}</dd>
            </div>
            <div>
              <dt>Carry forward (L / R)</dt>
              <dd>
                {formatNumber(bv.carryLeft)} / {formatNumber(bv.carryRight)}
              </dd>
            </div>
          </dl>
        </Card>
      </div>

      <div className="grid-2">
        <Card
          title="Rank progress"
          subtitle={rank.next ? `Next target: ${rank.next.name}` : 'Top rank achieved'}
          actions={<Link to={ROUTES.MEMBER_RANKS}>All ranks</Link>}
        >
          <div className={styles.rankHead}>
            <Badge tone="brand">{rank.current?.name ?? 'Unranked'}</Badge>
            {rank.current && (
              <Badge tone={rank.maintained ? 'success' : 'warning'}>
                {rank.maintained ? 'Maintained this month' : 'Maintenance pending'}
              </Badge>
            )}
          </div>
          {rank.next ? (
            <div className={styles.stack}>
              <ProgressBar label="Self BV" value={rank.selfBv} max={rank.next.selfBv} format={formatNumber} />
              <ProgressBar
                label="Left group BV"
                value={rank.leftBv}
                max={rank.next.promoBv}
                format={formatNumber}
              />
              <ProgressBar
                label="Right group BV"
                value={rank.rightBv}
                max={rank.next.promoBv}
                format={formatNumber}
              />
              <p className={styles.reward}>
                Reward on achieving: <strong>{formatCurrency(rank.next.growthBonus)}</strong> growth bonus +{' '}
                <strong>{rank.next.gift}</strong>
              </p>
            </div>
          ) : (
            <p>Congratulations — you have reached the highest rank.</p>
          )}
        </Card>

        {canViewIncome && (
          <Card title="Income by type" actions={<Link to={ROUTES.MEMBER_INCOME_REPORT}>Report</Link>}>
            <ul className={styles.incomeTypes}>
              {data.incomeByType.map((type) => (
                <li key={type.id}>
                  <span>{type.name}</span>
                  <strong className="num">{formatCurrency(type.total)}</strong>
                </li>
              ))}
            </ul>
          </Card>
        )}
      </div>

      <div className="grid-2">
        <Card
          title="Recent activity"
          actions={canViewIncome && <Link to={ROUTES.MEMBER_INCOME_REPORT}>View all</Link>}
        >
          {data.recentIncomes.length ? (
            <ul className={styles.activity}>
              {data.recentIncomes.map((income) => (
                <li key={income.id}>
                  <div>
                    <strong>{incomeName(income.type)}</strong>
                    <span>{formatDate(income.date)}</span>
                  </div>
                  <StatusBadge status={income.status} />
                  <span className="amount-credit">+ {formatCurrency(income.net)}</span>
                </li>
              ))}
            </ul>
          ) : (
            <EmptyState
              title="No income yet"
              text="Incentives appear here once your team starts purchasing."
            />
          )}
        </Card>

        <Card title="Recent joinees" actions={<Link to={ROUTES.MEMBER_ALL_DOWNLINE}>My team</Link>}>
          {data.recentJoinees.length ? (
            <ul className={styles.activity}>
              {data.recentJoinees.map((m) => (
                <li key={m.id}>
                  <Avatar name={m.name} size={36} muted={m.status !== 'active'} />
                  <div>
                    <strong>{m.name}</strong>
                    <span>
                      {m.id} · {m.position === 'left' ? 'Left' : 'Right'} · {formatDate(m.joinedAt)}
                    </span>
                  </div>
                  <StatusBadge status={m.status} />
                </li>
              ))}
            </ul>
          ) : (
            <EmptyState
              title="No team members yet"
              text="Share your referral link to start building your team."
              action={
                <Button to={ROUTES.MEMBER_REFERRAL} size="sm" icon={ArrowRight}>
                  Referral link
                </Button>
              }
            />
          )}
        </Card>
      </div>
    </>
  );
}
