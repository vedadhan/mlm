import { CircleAlert, CircleCheck, X } from 'lucide-react';
import { useCallback, useMemo, useState } from 'react';

import { ToastContext } from '@/context/contexts';
import cx from '@/utils/cx';

import styles from './ToastProvider.module.scss';

let toastSeq = 0;

export default function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const dismiss = useCallback((id) => setToasts((current) => current.filter((t) => t.id !== id)), []);

  const show = useCallback(
    (message, type) => {
      const id = ++toastSeq;
      setToasts((current) => [...current, { id, message, type }]);
      setTimeout(() => dismiss(id), 4000);
    },
    [dismiss],
  );

  const value = useMemo(
    () => ({ success: (message) => show(message, 'success'), error: (message) => show(message, 'error') }),
    [show],
  );

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className={styles.stack} aria-live="polite">
        {toasts.map((toast) => (
          <div key={toast.id} className={cx(styles.toast, styles[toast.type])} role="status">
            {toast.type === 'error' ? <CircleAlert size={18} /> : <CircleCheck size={18} />}
            <span>{toast.message}</span>
            <button type="button" onClick={() => dismiss(toast.id)} aria-label="Dismiss notification">
              <X size={16} />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}
