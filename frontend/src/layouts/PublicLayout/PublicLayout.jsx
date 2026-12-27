import { ChevronDown, Globe, Mail, Menu, Phone, X } from 'lucide-react';
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router';

import Button from '@/components/common/Button/Button';
import ContactLink from '@/components/common/ContactLink/ContactLink';
import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useLockBodyScroll from '@/hooks/useLockBodyScroll';
import useOpenUntilNavigate from '@/hooks/useOpenUntilNavigate';
import { COMPANY } from '@/config/company';
import usePlan from '@/hooks/usePlan';
import cx from '@/utils/cx';

import styles from './PublicLayout.module.scss';

const CURRENT_YEAR = new Date().getFullYear();

const NAV = [
  { label: 'Home', to: ROUTES.HOME, end: true },
  {
    label: 'About Us',
    children: [
      { label: 'About Company', to: ROUTES.ABOUT },
      { label: 'Our Mission', to: ROUTES.MISSION },
      { label: 'Our Vision', to: ROUTES.VISION },
    ],
  },
  { label: 'Products', to: ROUTES.PRODUCTS },
  { label: 'Business Plan', to: ROUTES.BUSINESS_PLAN },
  { label: 'Contact Us', to: ROUTES.CONTACT },
];

const navClass = ({ isActive }) => cx(styles.navLink, isActive && styles.navActive);

export default function PublicLayout() {
  const { isMember, isAdmin } = useAuth();
  const { categories } = usePlan();
  const { pathname } = useLocation();
  const [menuOpen, setMenuOpen] = useOpenUntilNavigate();
  useLockBodyScroll(menuOpen);

  const accountLink = isAdmin ? ROUTES.ADMIN_DASHBOARD : ROUTES.MEMBER_DASHBOARD;

  return (
    <div className={styles.layout}>
      <a href="#main-content" className={styles.skipLink}>
        Skip to content
      </a>

      <div className={styles.topbar}>
        <div className={styles.topbarInner}>
          <span className={styles.topbarEmail}>
            <Mail size={14} aria-hidden="true" /> <ContactLink kind="email" />
          </span>
          <span className={styles.topbarMotto}>{COMPANY.motto}</span>
          <a href={COMPANY.websiteUrl} target="_blank" rel="noreferrer">
            <Globe size={14} aria-hidden="true" /> {COMPANY.website}
          </a>
        </div>
      </div>

      <header className={styles.header}>
        <div className={styles.headerInner}>
          <Link to={ROUTES.HOME} aria-label={`${COMPANY.legalName} home`}>
            <Logo size={52} />
          </Link>

          <nav className={cx(styles.nav, menuOpen && styles.navOpen)} aria-label="Main">
            <ul>
              {NAV.map((item) =>
                item.children ? (
                  <li key={item.label} className={styles.hasMenu}>
                    <button
                      type="button"
                      className={cx(
                        styles.navLink,
                        item.children.some((c) => c.to === pathname) && styles.navActive,
                      )}
                      aria-haspopup="true"
                    >
                      {item.label} <ChevronDown size={14} aria-hidden="true" />
                    </button>
                    <ul className={styles.submenu}>
                      {item.children.map((child) => (
                        <li key={child.to}>
                          <NavLink to={child.to} className={navClass}>
                            {child.label}
                          </NavLink>
                        </li>
                      ))}
                    </ul>
                  </li>
                ) : (
                  <li key={item.to}>
                    <NavLink to={item.to} end={item.end} className={navClass}>
                      {item.label}
                    </NavLink>
                  </li>
                ),
              )}
            </ul>
            <div className={styles.navActions}>
              {isMember || isAdmin ? (
                <Button to={accountLink} size="sm">
                  My Account
                </Button>
              ) : (
                <>
                  <Button to={ROUTES.LOGIN} size="sm" variant="outline">
                    Login
                  </Button>
                  <Button to={ROUTES.REGISTER} size="sm">
                    Join Us
                  </Button>
                </>
              )}
            </div>
          </nav>

          <button
            type="button"
            className={styles.menuToggle}
            onClick={() => setMenuOpen((v) => !v)}
            aria-expanded={menuOpen}
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
          >
            {menuOpen ? <X size={24} /> : <Menu size={24} />}
          </button>
        </div>
      </header>

      <main id="main-content">
        <Outlet />
      </main>

      <footer className={styles.footer}>
        <div className={styles.footerGrid}>
          <div className={styles.footerAbout}>
            <Logo size={56} light />
            <p>
              {COMPANY.legalName} — Ayurvedic wellness products and a rewarding direct selling opportunity.{' '}
              {COMPANY.tagline}.
            </p>
          </div>
          <div>
            <h3>Company</h3>
            <ul>
              <li>
                <Link to={ROUTES.ABOUT}>About Company</Link>
              </li>
              <li>
                <Link to={ROUTES.BUSINESS_PLAN}>Business Plan</Link>
              </li>
              <li>
                <Link to={ROUTES.FAQ}>FAQ</Link>
              </li>
              <li>
                <Link to={ROUTES.REGISTER}>Join Network</Link>
              </li>
              <li>
                <Link to={ROUTES.LOGIN}>Member Login</Link>
              </li>
              <li>
                <Link to={ROUTES.ADMIN_LOGIN}>Admin Login</Link>
              </li>
            </ul>
          </div>
          <div>
            <h3>Products</h3>
            <ul>
              {categories.map((category) => (
                <li key={category.id}>
                  <Link to={`${ROUTES.PRODUCTS}?category=${category.id}`}>{category.name}</Link>
                </li>
              ))}
            </ul>
          </div>
          <div>
            <h3>Contact</h3>
            <ul className={styles.contact}>
              <li>
                <Mail size={15} aria-hidden="true" />
                <ContactLink kind="email" />
              </li>
              <li>
                <Globe size={15} aria-hidden="true" />
                <a href={COMPANY.websiteUrl} target="_blank" rel="noreferrer">
                  {COMPANY.website}
                </a>
              </li>
              <li>
                <Phone size={15} aria-hidden="true" />
                <ContactLink kind="phone" />
              </li>
            </ul>
          </div>
        </div>
        <div className={styles.copyright}>
          © {CURRENT_YEAR} {COMPANY.legalName}. All rights reserved.
        </div>
      </footer>

      <ScrollRestoration />
    </div>
  );
}
