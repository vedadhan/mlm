import { NavLink } from 'react-router';

import { ROUTES } from '@/config/constants';
import cx from '@/utils/cx';

import styles from './auth.module.scss';

// Member / Admin switch shown on both login pages, so the site's single "Login" button reaches either panel
export default function LoginSwitch() {
  const linkClass = ({ isActive }) => cx(styles.switchLink, isActive && styles.switchActive);
  return (
    <nav className={styles.switch} aria-label="Choose login">
      <NavLink to={ROUTES.LOGIN} className={linkClass}>
        Member
      </NavLink>
      <NavLink to={ROUTES.ADMIN_LOGIN} className={linkClass}>
        Admin
      </NavLink>
    </nav>
  );
}
