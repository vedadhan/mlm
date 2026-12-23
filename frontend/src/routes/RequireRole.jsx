import { Navigate, Outlet, useLocation } from 'react-router';

import { ROLES, ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';

// Route guard: renders child routes only for the given role, otherwise redirects to that role's login
export default function RequireRole({ role }) {
  const { role: currentRole } = useAuth();
  const location = useLocation();

  if (currentRole !== role) {
    const loginRoute = role === ROLES.ADMIN ? ROUTES.ADMIN_LOGIN : ROUTES.LOGIN;
    return <Navigate to={loginRoute} replace state={{ from: location.pathname }} />;
  }

  return <Outlet />;
}
