import { useCallback, useEffect, useMemo, useState } from 'react';

import { AUTH_UNAUTHORIZED_EVENT, ROLES, STORAGE_KEYS } from '@/config/constants';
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
      login: async (credentials) => persist(await authService.login(credentials)),
      adminLogin: async (credentials) => persist(await authService.adminLogin(credentials)),
      // Members registering someone into their downline stay signed in as themselves
      register: async (form, { signIn = true } = {}) => {
        const result = await authService.register(form);
        if (signIn) persist(result);
        return result;
      },
      updateUser: (changes) => persist({ ...session, user: { ...session.user, ...changes } }),
      logout,
    }),
    [session, persist, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
