import { Navigate, Outlet, useLocation } from 'react-router';

import { ROLES, ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';

// Route guard: renders child routes only for the given role, otherwise redirects to that role's login.
// Members signing in with a password issued by the admin are held on Change Password until they set their own.
export default function RequireRole({ role }) {
  const { role: currentRole, mustChangePassword } = useAuth();
  const location = useLocation();

  if (currentRole !== role) {
    const loginRoute = role === ROLES.ADMIN ? ROUTES.ADMIN_LOGIN : ROUTES.LOGIN;
    return <Navigate to={loginRoute} replace state={{ from: location.pathname }} />;
  }

  if (role === ROLES.MEMBER && mustChangePassword && location.pathname !== ROUTES.MEMBER_CHANGE_PASSWORD) {
    return <Navigate to={ROUTES.MEMBER_CHANGE_PASSWORD} replace />;
  }

  return <Outlet />;
}
