import { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';

import { AUTH_UNAUTHORIZED_EVENT } from '@/config/constants';
import { logout, refreshSession, selectSession } from '@/store/slices/authSlice';

// Keeps the stored session in step with the API: re-reads it on start-up and whenever the window regains
// focus (so a block or password reset by the admin reaches a signed-in member), and signs out on a 401.
export default function useSessionSync() {
  const dispatch = useDispatch();
  const signedIn = useSelector((state) => Boolean(selectSession(state)));

  useEffect(() => {
    if (!signedIn) return undefined;
    const sync = () => dispatch(refreshSession());
    const timer = setTimeout(sync, 0);
    window.addEventListener('focus', sync);
    return () => {
      clearTimeout(timer);
      window.removeEventListener('focus', sync);
    };
  }, [signedIn, dispatch]);

  useEffect(() => {
    const signOut = () => dispatch(logout());
    window.addEventListener(AUTH_UNAUTHORIZED_EVENT, signOut);
    return () => window.removeEventListener(AUTH_UNAUTHORIZED_EVENT, signOut);
  }, [dispatch]);
}
