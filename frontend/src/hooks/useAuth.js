import { useMemo } from 'react';
import { useDispatch, useSelector } from 'react-redux';

import { ROLES } from '@/config/constants';
import { can } from '@/config/permissions';
import {
  adminLogin,
  login,
  refreshSession,
  selectSession,
  signOut,
  updateUser,
} from '@/store/slices/authSlice';

// Auth state from the Redux store. login/adminLogin resolve with the session or throw { status, message }.
export default function useAuth() {
  const session = useSelector(selectSession);
  const dispatch = useDispatch();

  return useMemo(
    () => ({
      session,
      user: session?.user ?? null,
      role: session?.role ?? null,
      isMember: session?.role === ROLES.MEMBER,
      isAdmin: session?.role === ROLES.ADMIN,
      restrictions: session?.restrictions ?? null,
      mustChangePassword: Boolean(session?.mustChangePassword),
      can: (permission) => can(session, permission),
      login: (credentials) => dispatch(login(credentials)).unwrap(),
      adminLogin: (credentials) => dispatch(adminLogin(credentials)).unwrap(),
      updateUser: (changes) => dispatch(updateUser(changes)),
      refresh: () => dispatch(refreshSession()),
      logout: () => dispatch(signOut()),
    }),
    [session, dispatch],
  );
}
