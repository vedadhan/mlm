import { useMemo } from 'react';
import { useDispatch } from 'react-redux';

import { showToast } from '@/store/slices/toastSlice';

// toast.success(message) / toast.error(message) — toasts live in the Redux store, <Toaster /> renders them
export default function useToast() {
  const dispatch = useDispatch();
  return useMemo(
    () => ({
      success: (message) => dispatch(showToast(message, 'success')),
      error: (message) => dispatch(showToast(message, 'error')),
    }),
    [dispatch],
  );
}
