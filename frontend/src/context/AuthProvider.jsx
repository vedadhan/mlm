import { useCallback, useEffect, useMemo, useState } from 'react';

import { AUTH_UNAUTHORIZED_EVENT, ROLES, STORAGE_KEYS } from '@/config/constants';
import { can } from '@/config/permissions';
import { AuthContext } from '@/context/contexts';
import authService from '@/services/authService';
import storage from '@/utils/storage';

export default function AuthProvider({ children }) {
  const [session, setSession] = useState(() => storage.get(STORAGE_KEYS.SESSION));

  const persist = useCallback((next) => {
    if (next) {
      storage.set(STORAGE_KEYS.SESSION, next);
      storage.set(STORAGE_KEYS.AUTH_TOKEN, next.token);
    } else {
      storage.remove(STORAGE_KEYS.SESSION);
      storage.remove(STORAGE_KEYS.AUTH_TOKEN);
    }
    setSession(next);
  }, []);

  const logout = useCallback(() => persist(null), [persist]);

  // Pull the latest role, restrictions and password state from the API, so changes the admin makes
  // (blocking a login, hiding payouts, resetting a password) reach a member who is already signed in
  const refresh = useCallback(
    () =>
      authService.getSession().then(persist, (error) => {
        if (error.status === 401) logout();
      }),
    [persist, logout],
  );

  const signedIn = Boolean(session);
  useEffect(() => {
    if (!signedIn) return undefined;
    const sync = () => {
      refresh();
    };
    const timer = setTimeout(sync, 0);
    window.addEventListener('focus', sync);
    return () => {
      clearTimeout(timer);
      window.removeEventListener('focus', sync);
    };
  }, [signedIn, refresh]);

  useEffect(() => {
    window.addEventListener(AUTH_UNAUTHORIZED_EVENT, logout);
    return () => window.removeEventListener(AUTH_UNAUTHORIZED_EVENT, logout);
  }, [logout]);

  const value = useMemo(
    () => ({
      session,
      user: session?.user ?? null,
      role: session?.role ?? null,
      isMember: session?.role === ROLES.MEMBER,
      isAdmin: session?.role === ROLES.ADMIN,
      restrictions: session?.restrictions ?? null,
      mustChangePassword: Boolean(session?.mustChangePassword),
      can: (permission) => can(session, permission),
      login: async (credentials) => persist(await authService.login(credentials)),
      adminLogin: async (credentials) => persist(await authService.adminLogin(credentials)),
      updateUser: (changes) => persist({ ...session, user: { ...session.user, ...changes } }),
      refresh,
      logout,
    }),
    [session, persist, refresh, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
