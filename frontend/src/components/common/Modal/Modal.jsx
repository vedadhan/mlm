import { X } from 'lucide-react';
import { useEffect, useRef } from 'react';

import cx from '@/utils/cx';

import styles from './Modal.module.scss';

// Built on <dialog> for free focus trapping, Escape-to-close and top-layer stacking.
export default function Modal({ open, title, onClose, children, footer, size = 'md' }) {
  const ref = useRef(null);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal?.();
    if (!open && dialog.open) dialog.close?.();
  }, [open]);

  return (
    <dialog
      ref={ref}
      className={cx(styles.dialog, styles[size])}
      onClose={onClose}
      aria-labelledby="modal-title"
    >
      {open && (
        <div className={styles.panel}>
          <header className={styles.header}>
            <h2 id="modal-title" className={styles.title}>
              {title}
            </h2>
            <button type="button" className={styles.close} onClick={onClose} aria-label="Close">
              <X size={20} />
            </button>
          </header>
          <div className={styles.body}>{children}</div>
          {footer && <footer className={styles.footer}>{footer}</footer>}
        </div>
      )}
    </dialog>
  );
}
