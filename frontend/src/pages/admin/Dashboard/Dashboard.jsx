import { Banknote, IndianRupee, ShoppingBag, Users } from 'lucide-react';
import { Link } from 'react-router';

import BarChart from '@/components/charts/BarChart/BarChart';
import SplitMeter from '@/components/charts/SplitMeter/SplitMeter';
import Avatar from '@/components/common/Avatar/Avatar';
import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import Loader from '@/components/common/Loader/Loader';
import PageHeader from '@/components/common/PageHeader/PageHeader';
import StatCard from '@/components/common/StatCard/StatCard';
import { ROUTES } from '@/config/constants';
import useApi from '@/hooks/useApi';
import adminService from '@/services/adminService';
import { formatCurrency, formatDate, formatNumber } from '@/utils/format';

import styles from './Dashboard.module.scss';

export default function AdminDashboard() {
  const { data, loading } = useApi(() => adminService.getDashboard());
  if (loading) return <Loader />;

  const { members, sales, payouts, pending } = data;
  const queue = [
    { label: 'Join requests', count: pending.joinRequests, to: ROUTES.ADMIN_JOIN_REQUESTS },
    { label: 'KYC verifications', count: pending.kyc, to: ROUTES.ADMIN_KYC },
    { label: 'Withdrawal requests', count: pending.withdrawals, to: ROUTES.ADMIN_WITHDRAWALS },
    { label: 'Fund requests', count: pending.fundRequests, to: ROUTES.ADMIN_FUND_REQUESTS },
    { label: 'Orders to dispatch', count: pending.orders, to: ROUTES.ADMIN_ORDERS },
    { label: 'Open support tickets', count: pending.tickets, to: ROUTES.ADMIN_SUPPORT },
  ];

  return (
    <>
      <PageHeader eyebrow="Admin panel" title="Business overview" subtitle="Ayuvexa Lifecare Pvt. Ltd." />

      <div className="grid-stats">
        <StatCard
          label="Total members"
          value={formatNumber(members.total)}
          hint={`${members.today} joined today`}
          icon={Users}
          to={ROUTES.ADMIN_MEMBERS}
        />
        <StatCard
          label="Product sales"
          value={formatCurrency(sales.total)}
          hint={`${formatNumber(sales.bv)} BV · ${sales.orders} orders`}
          icon={ShoppingBag}
          tone="blue"
          to={ROUTES.ADMIN_ORDERS}
        />
        <StatCard
          label="Payouts released"
          value={formatCurrency(payouts.paid)}
          icon={Banknote}
          to={ROUTES.ADMIN_WITHDRAWALS}
        />
        <StatCard
          label="Pending payouts"
          value={formatCurrency(payouts.pending)}
          icon={IndianRupee}
          tone="gold"
          to={ROUTES.ADMIN_WITHDRAWALS}
        />
      </div>

      <div className="grid-main-side">
        <Card title="Sales overview" subtitle="Order value (DP) per month, excluding cancelled orders">
          <BarChart data={data.salesSeries} format={formatCurrency} title="Monthly sales" />
        </Card>
        <Card title="Action queue">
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
          <div className={styles.split}>
            <SplitMeter
              left={{ label: 'Active', value: members.active }}
              right={{ label: 'Inactive', value: members.inactive }}
            />
          </div>
        </Card>
      </div>

      <div className="grid-2">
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
        <Card title="Latest orders" actions={<Link to={ROUTES.ADMIN_ORDERS}>View all</Link>}>
          <ul className={styles.list}>
            {data.recentOrders.map((o) => (
              <li key={o.id}>
                <div>
                  <strong>
                    {o.id} · {formatCurrency(o.totalDp)}
                  </strong>
                  <span>
                    {o.memberName} · {formatDate(o.date)}
                  </span>
                </div>
                <StatusBadge status={o.status} />
              </li>
            ))}
          </ul>
        </Card>
      </div>
    </>
  );
}
