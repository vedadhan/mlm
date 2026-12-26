import { ChevronDown, LogOut, Maximize, Menu, Minimize, ShieldAlert, ShoppingCart, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link, NavLink, Outlet, ScrollRestoration, useLocation, useMatches, useNavigate } from 'react-router';

import Avatar from '@/components/common/Avatar/Avatar';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import Logo from '@/components/common/Logo/Logo';
import { ROUTES } from '@/config/constants';
import { PERMISSIONS } from '@/config/permissions';
import useAuth from '@/hooks/useAuth';
import useCart from '@/hooks/useCart';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import useLockBodyScroll from '@/hooks/useLockBodyScroll';
import useOpenUntilNavigate from '@/hooks/useOpenUntilNavigate';
import usePlan from '@/hooks/usePlan';
import { filterNav } from '@/layouts/navigation';
import { selectSidebarCollapsed, toggleSidebar } from '@/store/slices/uiSlice';
import cx from '@/utils/cx';

import styles from './PanelLayout.module.scss';

const CURRENT_YEAR = new Date().getFullYear();

// Label of the group holding the current page. The longest matching path wins, because some pages sit under
// another group's path (Activation → /member/wallet/fund-request vs Income Wallet → /member/wallet).
function findActiveGroup(nav, pathname) {
  let best = { label: null, length: 0 };
  for (const { label, children = [] } of nav) {
    for (const { to } of children) {
      const matches = pathname === to || pathname.startsWith(`${to}/`);
      if (matches && to.length > best.length) best = { label, length: to.length };
    }
  }
  return best.label;
}

// Sidebar accordion: one group open at a time. The current page's group is open by default; a click
// overrides that until the next navigation.
function useNavAccordion(nav, pathname) {
  const activeGroup = findActiveGroup(nav, pathname);
  const [choice, setChoice] = useState(null);
  const openGroup = choice?.pathname === pathname ? choice.label : activeGroup;
  const toggleGroup = (label) => setChoice({ pathname, label: label === openGroup ? null : label });
  return { activeGroup, openGroup, toggleGroup };
}

function NavGroup({ item, containsActive, open, onToggle }) {
  const Icon = item.icon;
  return (
    <li>
      <button
        type="button"
        className={cx(styles.link, containsActive && styles.groupActive)}
        aria-expanded={open}
        onClick={onToggle}
      >
        <Icon size={18} aria-hidden="true" />
        <span>{item.label}</span>
        <ChevronDown size={16} className={cx(styles.chevron, open && styles.open)} aria-hidden="true" />
      </button>
      {open && (
        <ul className={styles.subnav}>
          {item.children.map((child) => (
            <li key={child.to}>
              <NavLink
                to={child.to}
                end={child.end}
                className={({ isActive }) => cx(styles.sublink, isActive && styles.active)}
              >
                {child.label}
              </NavLink>
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

function AccessDenied({ homeRoute }) {
  return (
    <Card>
      <EmptyState
        icon={ShieldAlert}
        title="Access restricted"
        text="You don't have permission to open this page. If you think this is a mistake, contact the administrator."
        action={<Link to={homeRoute}>Back to dashboard</Link>}
      />
    </Card>
  );
}

function useFullscreen() {
  const [active, setActive] = useState(() => Boolean(document.fullscreenElement));
  useEffect(() => {
    const sync = () => setActive(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', sync);
    return () => document.removeEventListener('fullscreenchange', sync);
  }, []);
  const supported = Boolean(document.documentElement.requestFullscreen);
  const toggle = () =>
    (document.fullscreenElement
      ? document.exitFullscreen()
      : document.documentElement.requestFullscreen()
    ).catch(() => {});
  return { active, supported, toggle };
}

// Shared shell for the member and admin panels: collapsible sidebar + top bar + breadcrumb.
// theme="admin" switches to the admin look (slate sidebar, gradient top bar).
export default function PanelLayout({ nav, homeRoute, roleLabel, showCart = false, theme = 'member' }) {
  const { user, logout, can, mustChangePassword } = useAuth();
  const cart = useCart();
  const { incentives } = usePlan();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const matches = useMatches();
  const [sidebarOpen, setSidebarOpen] = useOpenUntilNavigate();
  const [menuOpen, setMenuOpen] = useOpenUntilNavigate();
  // Desktop only: the menu button hides the fixed sidebar to give tables the full width
  const collapsed = useSelector(selectSidebarCollapsed);
  const dispatch = useDispatch();
  const fullscreen = useFullscreen();
  useLockBodyScroll(sidebarOpen);

  const title = [...matches].reverse().find((m) => m.handle?.title)?.handle.title ?? 'Dashboard';
  useDocumentTitle(title);

  // RBAC: the sidebar shows only permitted items, and a route whose handle names a permission the user
  // lacks renders "Access restricted" (the API refuses the data too). While a temporary password is
  // pending, the menu is reduced to Change Password.
  const visibleNav = mustChangePassword
    ? []
    : filterNav(nav, can, (id) => incentives.some((t) => t.id === id));
  const { activeGroup, openGroup, toggleGroup } = useNavAccordion(visibleNav, pathname);
  const allowed = matches.every((m) => !m.handle?.permission || can(m.handle.permission));

  const handleLogout = () => {
    logout();
    navigate(homeRoute === ROUTES.ADMIN_DASHBOARD ? ROUTES.ADMIN_LOGIN : ROUTES.LOGIN, { replace: true });
  };

  return (
    <div className={cx(styles.shell, theme === 'admin' && styles.admin, collapsed && styles.collapsed)}>
      <a href="#panel-content" className={styles.skipLink}>
        Skip to content
      </a>

      <aside className={cx(styles.sidebar, sidebarOpen && styles.sidebarOpen)} aria-label="Main navigation">
        <div className={styles.sidebarHead}>
          <Link to={homeRoute} className={styles.brand}>
            <Logo size={40} light />
          </Link>
          <button
            type="button"
            className={styles.closeSidebar}
            onClick={() => setSidebarOpen(false)}
            aria-label="Close menu"
          >
            <X size={20} />
          </button>
        </div>
        <nav className={styles.nav}>
          <ul>
            {visibleNav.map((item) =>
              item.children ? (
                <NavGroup
                  key={item.label}
                  item={item}
                  containsActive={item.label === activeGroup}
                  open={item.label === openGroup}
                  onToggle={() => toggleGroup(item.label)}
                />
              ) : (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    className={({ isActive }) => cx(styles.link, isActive && styles.active)}
                  >
                    <item.icon size={18} aria-hidden="true" />
                    <span>{item.label}</span>
                  </NavLink>
                </li>
              ),
            )}
            <li>
              <button type="button" className={styles.link} onClick={handleLogout}>
                <LogOut size={18} aria-hidden="true" />
                <span>Logout</span>
              </button>
            </li>
          </ul>
        </nav>
      </aside>
      {sidebarOpen && (
        <div className={styles.backdrop} onClick={() => setSidebarOpen(false)} aria-hidden="true" />
      )}

      <div className={styles.main}>
        <header className={styles.topbar}>
          <button
            type="button"
            className={styles.menuButton}
            onClick={() => setSidebarOpen(true)}
            aria-label="Open menu"
          >
            <Menu size={22} />
          </button>
          <button
            type="button"
            className={styles.collapseButton}
            onClick={() => dispatch(toggleSidebar())}
            aria-label={collapsed ? 'Show menu' : 'Hide menu'}
            aria-pressed={collapsed}
          >
            <Menu size={22} />
          </button>
          {fullscreen.supported && (
            <button
              type="button"
              className={styles.fullscreenButton}
              onClick={fullscreen.toggle}
              aria-label={fullscreen.active ? 'Exit full screen' : 'Full screen'}
            >
              {fullscreen.active ? <Minimize size={18} /> : <Maximize size={18} />}
            </button>
          )}
          <h1 className={styles.pageTitle}>{title}</h1>

          <div className={styles.topActions}>
            {showCart && can(PERMISSIONS.SHOP_ORDER) && !mustChangePassword && (
              <Link to={ROUTES.MEMBER_CART} className={styles.cart} aria-label={`Cart, ${cart.count} items`}>
                <ShoppingCart size={20} />
                {cart.count > 0 && <span className={styles.cartCount}>{cart.count}</span>}
              </Link>
            )}
            <div className={styles.userMenu}>
              <button
                type="button"
                className={styles.userButton}
                onClick={() => setMenuOpen((v) => !v)}
                aria-expanded={menuOpen}
              >
                <Avatar name={user?.name} size={36} />
                <span className={styles.userText}>
                  <strong>{user?.name}</strong>
                  <span>
                    {roleLabel} · {user?.id}
                  </span>
                </span>
                <ChevronDown size={16} aria-hidden="true" />
              </button>
              {menuOpen && (
                <div className={styles.dropdown}>
                  {showCart && can(PERMISSIONS.PROFILE_VIEW) && !mustChangePassword && (
                    <Link to={ROUTES.MEMBER_PROFILE}>My Profile</Link>
                  )}
                  {showCart && can(PERMISSIONS.PASSWORD_CHANGE) && (
                    <Link to={ROUTES.MEMBER_CHANGE_PASSWORD}>Change Password</Link>
                  )}
                  <Link to={ROUTES.HOME}>Visit Website</Link>
                  <button type="button" onClick={handleLogout}>
                    Logout
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <div className={styles.breadcrumb}>
          <Link to={homeRoute}>Home</Link>
          <span aria-hidden="true">/</span>
          <span>{title}</span>
        </div>

        <main id="panel-content" className={styles.content}>
          {/* Keyed by path: pages shared by several menu items (e.g. KYC pending / verified) start fresh */}
          {allowed ? <Outlet key={pathname} /> : <AccessDenied homeRoute={homeRoute} />}
        </main>

        <footer className={styles.footer}>
          Copyright © {CURRENT_YEAR} <strong>Ayuvexa Lifecare Pvt. Ltd.</strong> All rights reserved.
        </footer>
      </div>
      <ScrollRestoration />
    </div>
  );
}
