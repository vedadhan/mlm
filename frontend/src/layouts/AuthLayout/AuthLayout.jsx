import { ArrowLeft, Leaf, ShieldCheck, TrendingUp } from 'lucide-react';
import { Link, Outlet, ScrollRestoration } from 'react-router';

import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import { COMPANY } from '@/config/company';

import styles from './AuthLayout.module.scss';

const CURRENT_YEAR = new Date().getFullYear();

const POINTS = [
  { icon: TrendingUp, text: 'Track your team, BV and eligible incentives' },
  { icon: Leaf, text: 'Order Ayurvedic products at distributor price' },
  { icon: ShieldCheck, text: 'Secure wallet, KYC and withdrawals' },
];

export default function AuthLayout() {
  return (
    <div className={styles.layout}>
      <aside className={styles.brandPanel}>
        <Link to={ROUTES.HOME} aria-label="Back to home">
          <Logo size={64} light />
        </Link>
        <div className={styles.pitch}>
          <h1>
            Wellness begins with a better <em>tomorrow.</em>
          </h1>
          <p>Your Ayuvexa member journey, all in one place.</p>
          <div className={styles.card}>
            <strong>Grow with confidence</strong>
            <ul>
              {POINTS.map(({ icon: Icon, text }) => (
                <li key={text}>
                  <Icon size={18} aria-hidden="true" /> {text}
                </li>
              ))}
            </ul>
          </div>
        </div>
        <span className={styles.copy}>
          © {CURRENT_YEAR} {COMPANY.legalName}
        </span>
      </aside>

      <main className={styles.formPanel}>
        <Link to={ROUTES.HOME} className={styles.back}>
          <ArrowLeft size={16} aria-hidden="true" /> Back to website
        </Link>
        <div className={styles.formInner}>
          <Outlet />
        </div>
      </main>
      <ScrollRestoration />
    </div>
  );
}
