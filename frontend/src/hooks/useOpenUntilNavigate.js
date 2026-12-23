import { useCallback, useState } from 'react';
import { useLocation } from 'react-router';

// Open/closed state for menus and drawers that should close automatically on navigation.
// Stores the path it was opened on, so a route change closes it without an effect.
export default function useOpenUntilNavigate() {
  const { pathname } = useLocation();
  const [openedOn, setOpenedOn] = useState(null);
  const open = openedOn === pathname;

  const setOpen = useCallback(
    (next) =>
      setOpenedOn((current) => {
        const isOpen = current === pathname;
        const value = typeof next === 'function' ? next(isOpen) : next;
        return value ? pathname : null;
      }),
    [pathname],
  );

  return [open, setOpen];
}
