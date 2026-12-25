import {
  ArrowRight,
  CalendarCheck,
  CalendarDays,
  GitMerge,
  IndianRupee,
  MoveLeft,
  MoveRight,
  Package,
  UserCheck,
  UserPlus,
  Users,
  UserX,
  Wallet,
  Zap,
} from 'lucide-react';
import { Link } from 'react-router';

import BarChart from '@/components/charts/BarChart/BarChart';
import SplitMeter from '@/components/charts/SplitMeter/SplitMeter';
import Avatar from '@/components/common/Avatar/Avatar';
import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Icon from '@/components/common/Icon/Icon';
import Loader from '@/components/common/Loader/Loader';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import ProgressBar from '@/components/common/ProgressBar/ProgressBar';
import ReferralLinks from '@/components/team/ReferralLinks/ReferralLinks';
import { ROUTES, toPath } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import cx from '@/utils/cx';
import { formatCurrency, formatDate, formatNumber } from '@/utils/format';
import { queryState, useGetMemberDashboardQuery } from '@/store/api';

import styles from './Dashboard.module.scss';

// Bold gradient tile, like the classic binary-plan home page. `icon` is a component or an Icon name.
function Tile({ label, value, sub, icon: IconComponent, tone, to }) {
  const body = (
    <>
      <span className={styles.tileIcon}>
        {typeof IconComponent === 'string' ? (
          <Icon name={IconComponent} size={28} />
        ) : (
          <IconComponent size={28} aria-hidden="true" />
        )}
      </span>
      <span className={styles.tileText}>
        <span className={styles.tileLabel}>{label}</span>
        <strong className={styles.tileValue}>{value}</strong>
        {sub && <span className={styles.tileSub}>{sub}</span>}
      </span>
    </>
  );
  const className = cx(styles.tile, styles[tone]);
  return to ? (
    <Link to={to} className={cx(className, styles.tileLink)}>
      {body}
    </Link>
  ) : (
    <div className={className}>{body}</div>
  );
}

function TileGroup({ title, action, children }) {
  return (
    <section className={styles.group} aria-label={title}>
      <header className={styles.groupHead}>
        <h2>{title}</h2>
        {action}
      </header>
      <div className={styles.tiles}>{children}</div>
    </section>
  );
}

const incomePath = (id) => toPath(ROUTES.MEMBER_INCOME_TYPE, { incomeType: id });

export default function Dashboard() {
  const { user } = useAuth();
  const { data, loading } = queryState(useGetMemberDashboardQuery(user.id));

  if (loading) return <Loader />;

  const { member, team, bv, rank, canViewIncome } = data;
  const firstName = member.name.split(' ')[0];
  const active = member.status === 'active';

  return (
    <>
      <PageHeader
        eyebrow="Welcome back"
        title={`Hello, ${firstName}!`}
        subtitle="Here is your business overview at a glance."
        actions={
          <>
            <Button to={ROUTES.MEMBER_ACTIVATE} variant="light" icon={Zap}>
              Activate ID
            </Button>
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
            {active ? 'Active (paid)' : 'Inactive (free)'}
          </span>
        </div>
      </PageHeader>

      {!active && (
        <div className={styles.notice} role="status">
          Your ID is not active yet. Activate it with a joining package from your top-up wallet to start
          earning.
          <Link to={ROUTES.MEMBER_ACTIVATE}>Activate now →</Link>
        </div>
      )}

      <Card
        title="Grow your team"
        subtitle="Share a link — new members join on the side you choose."
        actions={<Link to={ROUTES.MEMBER_REFERRAL}>Referral tips</Link>}
      >
        <ReferralLinks sponsorId={member.id} />
      </Card>

      <TileGroup title="My account">
        <Tile label="Joining date" value={formatDate(member.joinedAt)} icon={CalendarDays} tone="teal" />
        <Tile
          label="Activation date"
          value={active ? formatDate(member.activatedAt) : 'Not active'}
          icon={CalendarCheck}
          tone="green"
        />
        <Tile
          label="My package"
          value={data.package ? formatCurrency(data.package.amount) : '—'}
          sub={data.package ? `${data.package.name} · ${formatNumber(data.package.bv)} BV` : 'No package yet'}
          icon={Package}
          tone="orange"
          to={ROUTES.MEMBER_ACTIVATE}
        />
        <Tile
          label="Top-up wallet"
          value={formatCurrency(data.topupBalance)}
          sub="For ID activations"
          icon={Zap}
          tone="teal"
          to={ROUTES.MEMBER_TOPUP_WALLET}
        />
        <Tile
          label="Income wallet"
          value={formatCurrency(data.walletBalance)}
          sub="Available to withdraw"
          icon={Wallet}
          tone="green"
          to={ROUTES.MEMBER_WALLET}
        />
      </TileGroup>

      <TileGroup title="My team" action={<Link to={ROUTES.MEMBER_GENEALOGY}>View tree</Link>}>
        <Tile
          label="Total team"
          value={formatNumber(team.total)}
          sub={`Left ${team.left} · Right ${team.right}`}
          icon={Users}
          tone="teal"
          to={ROUTES.MEMBER_ALL_DOWNLINE}
        />
        <Tile label="Paid team" value={formatNumber(team.active)} icon={UserCheck} tone="green" />
        <Tile label="Unpaid team" value={formatNumber(team.inactive)} icon={UserX} tone="orange" />
        <Tile
          label="Direct team"
          value={formatNumber(team.direct)}
          sub="Sponsored by you"
          icon={UserPlus}
          tone="teal"
          to={ROUTES.MEMBER_DIRECT_TEAM}
        />
        <Tile label="Paid direct" value={formatNumber(team.directActive)} icon={UserCheck} tone="green" />
        <Tile
          label="Free direct"
          value={formatNumber(team.direct - team.directActive)}
          icon={UserX}
          tone="orange"
        />
      </TileGroup>

      {canViewIncome && (
        <TileGroup title="My earnings" action={<Link to={ROUTES.MEMBER_INCOME_REPORT}>Income report</Link>}>
          {data.incomeByType
            .filter((type) => type.total > 0)
            .map((type, index) => (
              <Tile
                key={type.id}
                label={type.name}
                value={formatCurrency(type.total)}
                sub={`Current (unpaid): ${formatCurrency(type.unpaid)}`}
                icon={type.icon}
                tone={['teal', 'green', 'orange'][index % 3]}
                to={incomePath(type.id)}
              />
            ))}
          <Tile
            label="Net income"
            value={formatCurrency(data.totalEarnings)}
            sub={`Current (unpaid): ${formatCurrency(data.unpaidEarnings)}`}
            icon={IndianRupee}
            tone="blue"
            to={ROUTES.MEMBER_INCOME_REPORT}
          />
        </TileGroup>
      )}

      <TileGroup
        title="Binary business"
        action={canViewIncome && <Link to={incomePath('matching-bonus')}>Matching closings</Link>}
      >
        <Tile label="Total left BV" value={formatNumber(bv.left)} icon={MoveLeft} tone="teal" />
        <Tile label="Total right BV" value={formatNumber(bv.right)} icon={MoveRight} tone="teal" />
        <Tile
          label="Carry forward"
          value={`${formatNumber(bv.carryLeft)} / ${formatNumber(bv.carryRight)}`}
          sub="Unmatched left / right BV"
          icon={GitMerge}
          tone="orange"
        />
        <Tile
          label="Matched BV"
          value={formatNumber(bv.matched)}
          sub="Paid in weekly closings"
          icon={GitMerge}
          tone="green"
        />
      </TileGroup>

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

        <Card title="Team balance" actions={<Link to={ROUTES.MEMBER_GENEALOGY}>View tree</Link>}>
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
