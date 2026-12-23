import { CircleAlert, CircleCheck, X } from 'lucide-react';
import { useDispatch, useSelector } from 'react-redux';

import { dismissToast, selectToasts } from '@/store/slices/toastSlice';
import cx from '@/utils/cx';

import styles from './Toaster.module.scss';

// Renders the toasts held in the Redux store
export default function Toaster() {
  const toasts = useSelector(selectToasts);
  const dispatch = useDispatch();

  return (
    <div className={styles.stack} aria-live="polite">
      {toasts.map((toast) => (
        <div key={toast.id} className={cx(styles.toast, styles[toast.type])} role="status">
          {toast.type === 'error' ? <CircleAlert size={18} /> : <CircleCheck size={18} />}
          <span>{toast.message}</span>
          <button
            type="button"
            onClick={() => dispatch(dismissToast(toast.id))}
            aria-label="Dismiss notification"
          >
            <X size={16} />
          </button>
        </div>
      ))}
    </div>
  );
}
