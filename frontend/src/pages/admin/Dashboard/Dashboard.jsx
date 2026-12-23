import {
  ArrowDown,
  ArrowUp,
  Award,
  BadgeIndianRupee,
  Banknote,
  FileClock,
  Gift,
  HandCoins,
  IndianRupee,
  Package,
  ShoppingBag,
  TrendingUp,
  UserCheck,
  UserMinus,
  UserPlus,
  UserRound,
  UserX,
  Users,
  Wallet,
} from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';

import AreaChart from '@/components/charts/AreaChart/AreaChart';
import BarChart from '@/components/charts/BarChart/BarChart';
import DonutChart from '@/components/charts/DonutChart/DonutChart';
import Avatar from '@/components/common/Avatar/Avatar';
import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import Loader from '@/components/common/Loader/Loader';
import Tabs from '@/components/common/Tabs/Tabs';
import { ROUTES } from '@/config/constants';
import cx from '@/utils/cx';
import { formatCurrency, formatDate, formatIndianShort, formatNumber } from '@/utils/format';
import { queryState, useGetAdminDashboardQuery } from '@/store/api';

import styles from './Dashboard.module.scss';

const TONES = ['teal', 'orange', 'green'];

function KpiCard({ title, value, icon: Icon, to, tone }) {
  return (
    <Link to={to} className={cx(styles.kpi, styles[tone])}>
      <Icon className={styles.kpiIcon} size={44} strokeWidth={1.75} aria-hidden="true" />
      <span className={styles.kpiText}>
        <span className={styles.kpiTitle}>{title}</span>
        <strong className={styles.kpiValue}>{value}</strong>
      </span>
    </Link>
  );
}

const shortRupees = (value) => `₹${formatIndianShort(value)}`;

export default function AdminDashboard() {
  const { data, loading } = queryState(useGetAdminDashboardQuery());
  const [range, setRange] = useState('month');
  const [year, setYear] = useState(() => new Date().getFullYear());
  if (loading) return <Loader />;

  const { cards, pending, orders } = data;
  const kpis = [
    {
      title: 'Total Income',
      value: `${formatCurrency(cards.income.total)} / ${formatCurrency(cards.income.today)}`,
      icon: IndianRupee,
      to: ROUTES.ADMIN_ACTIVATION_REPORT,
    },
    {
      title: 'Total Spend',
      value: `${formatCurrency(cards.spend.total)} / ${formatCurrency(cards.spend.today)}`,
      icon: Banknote,
      to: ROUTES.ADMIN_PAID_PAYMENTS,
    },
    {
      title: 'Total Withdrawal Today',
      value: formatCurrency(cards.withdrawalToday),
      icon: HandCoins,
      to: ROUTES.ADMIN_PAID_PAYMENTS,
    },
    {
      title: 'Total Registration Today',
      value: formatNumber(cards.registrationsToday),
      icon: UserRound,
      to: ROUTES.ADMIN_MEMBERS,
    },
    {
      title: 'Total Paid Today',
      value: formatNumber(cards.paidToday),
      icon: UserPlus,
      to: ROUTES.ADMIN_ACTIVATION_REPORT,
    },
    {
      title: 'Total Free Today',
      value: formatNumber(cards.freeToday),
      icon: UserRound,
      to: ROUTES.ADMIN_ACTIVATE,
    },
    { title: 'Total Member', value: formatNumber(cards.totalMembers), icon: Users, to: ROUTES.ADMIN_MEMBERS },
    {
      title: 'Active Member',
      value: formatNumber(cards.activeMembers),
      icon: UserCheck,
      to: ROUTES.ADMIN_MEMBERS,
    },
    {
      title: 'Inactive Member',
      value: formatNumber(cards.inactiveMembers),
      icon: UserMinus,
      to: ROUTES.ADMIN_ACTIVATE,
    },
    {
      title: 'Blocked Member',
      value: formatNumber(cards.blockedMembers),
      icon: UserX,
      to: ROUTES.ADMIN_MEMBER_ACCESS,
    },
    {
      title: 'Requested Withdrawal',
      value: formatCurrency(cards.requestedWithdrawal),
      icon: Wallet,
      to: ROUTES.ADMIN_WITHDRAWALS,
    },
    {
      title: 'Paid Withdrawal',
      value: formatCurrency(cards.paidWithdrawal),
      icon: BadgeIndianRupee,
      to: ROUTES.ADMIN_PAID_PAYMENTS,
    },
    {
      title: 'Unpaid Withdrawal',
      value: formatCurrency(cards.unpaidWithdrawal),
      icon: FileClock,
      to: ROUTES.ADMIN_WITHDRAWALS,
    },
    {
      title: 'Unrequested Withdrawal',
      value: formatCurrency(cards.unrequestedWithdrawal),
      icon: Wallet,
      to: ROUTES.ADMIN_TRANSACTIONS,
    },
    {
      title: 'Pending Rewards',
      value: formatNumber(pending.rewards),
      icon: Gift,
      to: ROUTES.ADMIN_REWARD_DELIVERY,
    },
  ];

  const change = orders.previous
    ? Math.round(((orders.current - orders.previous) / orders.previous) * 100)
    : null;
  const ChangeIcon = change !== null && change < 0 ? ArrowDown : ArrowUp;

  const summary = data.yearly[year];
  const updates = [
    {
      icon: Users,
      label: 'New Joinings',
      sub: `${formatNumber(summary.activations)} IDs activated`,
      value: formatNumber(summary.joinings),
    },
    {
      icon: Package,
      label: 'Activation Turnover',
      sub: `${formatNumber(summary.activations)} kits`,
      value: shortRupees(summary.activationAmount),
    },
    {
      icon: ShoppingBag,
      label: 'Product Sales',
      sub: `${formatNumber(summary.orders)} orders · ${formatNumber(summary.bv)} BV`,
      value: shortRupees(summary.sales),
    },
    {
      icon: TrendingUp,
      label: 'Income Generated',
      sub: 'Net of TDS & admin charges',
      value: shortRupees(summary.incomes),
    },
    {
      icon: Banknote,
      label: 'Payouts Released',
      sub: 'Approved withdrawals',
      value: shortRupees(summary.payouts),
    },
    {
      icon: Award,
      label: 'Rank Rewards',
      sub: 'Ranks achieved',
      value: formatNumber(summary.rewards),
    },
  ];

  const queue = [
    { label: 'Join requests', count: pending.joinRequests, to: ROUTES.ADMIN_JOIN_REQUESTS },
    { label: 'KYC documents', count: pending.kyc, to: ROUTES.ADMIN_KYC },
    { label: 'Wallet approvals', count: pending.fundRequests, to: ROUTES.ADMIN_FUND_REQUESTS },
    { label: 'Withdrawal requests', count: pending.withdrawals, to: ROUTES.ADMIN_WITHDRAWALS },
    { label: 'Kits to deliver', count: pending.deliveries, to: ROUTES.ADMIN_PACKAGE_DELIVERY },
    { label: 'Rewards to deliver', count: pending.rewards, to: ROUTES.ADMIN_REWARD_DELIVERY },
    { label: 'Orders to dispatch', count: pending.orders, to: ROUTES.ADMIN_ORDERS },
    { label: 'Open complaints', count: pending.tickets, to: ROUTES.ADMIN_SUPPORT },
    { label: 'Website enquiries', count: pending.enquiries, to: ROUTES.ADMIN_ENQUIRIES },
  ];

  return (
    <>
      <div className={styles.kpis}>
        {kpis.map((kpi, index) => (
          <KpiCard key={kpi.title} {...kpi} tone={TONES[index % TONES.length]} />
        ))}
      </div>

      <h2 className={styles.sectionTitle}>Business Overview</h2>

      <div className={styles.charts}>
        <Card
          className={styles.turnover}
          title="Company turnover"
          subtitle="Product sales + ID activations"
          actions={
            <Tabs
              value={range}
              onChange={setRange}
              label="Turnover period"
              tabs={[
                { id: 'week', label: 'Week' },
                { id: 'month', label: 'Month' },
              ]}
            />
          }
        >
          <AreaChart
            data={data.turnover[range]}
            format={formatCurrency}
            axisFormat={shortRupees}
            title={range === 'week' ? 'Turnover per week' : 'Turnover per month'}
          />
        </Card>

        <Card title="Orders" subtitle="Orders placed per month">
          <div className={styles.headline}>
            <strong>{formatNumber(orders.current)}</strong>
            {change !== null && (
              <span className={cx(styles.change, change < 0 && styles.down)}>
                <ChangeIcon size={14} aria-hidden="true" />
                {Math.abs(change)}% vs last month
              </span>
            )}
          </div>
          <BarChart data={orders.series} format={formatNumber} title="Orders per month" height={180} />
        </Card>

        <Card title="Region Statistics" subtitle="Members by state">
          <DonutChart data={data.regions} totalLabel="Members" title="Members by state" />
        </Card>
      </div>

      <div className={styles.bottom}>
        <Card
          title="Latest Update"
          actions={
            <select
              className={styles.yearSelect}
              value={year}
              onChange={(e) => setYear(Number(e.target.value))}
              aria-label="Year"
            >
              {Object.keys(data.yearly)
                .sort((a, b) => b - a)
                .map((y) => (
                  <option key={y} value={y}>
                    {y}
                  </option>
                ))}
            </select>
          }
        >
          <ul className={styles.updates}>
            {updates.map(({ icon: Icon, label, sub, value }, index) => (
              <li key={label}>
                <span className={cx(styles.updateIcon, styles[TONES[index % TONES.length]])}>
                  <Icon size={18} aria-hidden="true" />
                </span>
                <span className={styles.updateText}>
                  <strong>{label}</strong>
                  <span>{sub}</span>
                </span>
                <strong className={styles.updateValue}>{value}</strong>
              </li>
            ))}
          </ul>
        </Card>

        <Card title="Action queue" subtitle="Items waiting for the admin">
          <ul className={styles.queue}>
            {queue.map((item) => (
              <li key={item.label}>
                <Link to={item.to}>
                  <span>{item.label}</span>
                  <strong data-zero={item.count === 0 || undefined}>{item.count}</strong>
                </Link>
              </li>
            ))}
          </ul>
        </Card>

        <Card title="Latest members" actions={<Link to={ROUTES.ADMIN_MEMBERS}>View all</Link>}>
          <ul className={styles.list}>
            {data.recentMembers.map((m) => (
              <li key={m.id}>
                <Avatar name={m.name} size={36} muted={m.status !== 'active'} />
                <div>
                  <strong>{m.name}</strong>
                  <span>
                    {m.id} · {m.city} · {formatDate(m.joinedAt)}
                  </span>
                </div>
                <StatusBadge status={m.status} />
              </li>
            ))}
          </ul>
        </Card>
      </div>
    </>
  );
}
