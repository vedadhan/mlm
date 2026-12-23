import { Link } from 'react-router';

import cx from '@/utils/cx';

import styles from './Button.module.scss';

// Renders a <Link> when `to` is given, otherwise a <button>.
export default function Button({
  children,
  variant = 'primary',
  size = 'md',
  type = 'button',
  fullWidth = false,
  loading = false,
  icon: IconComponent,
  to,
  className,
  disabled,
  ...rest
}) {
  const classes = cx(styles.button, styles[variant], styles[size], fullWidth && styles.fullWidth, className);
  const content = (
    <>
      {loading ? (
        <span className={styles.spinner} aria-hidden="true" />
      ) : (
        IconComponent && <IconComponent size={size === 'sm' ? 15 : 18} aria-hidden="true" />
      )}
      {children}
    </>
  );

  if (to) {
    return (
      <Link to={to} className={classes} {...rest}>
        {content}
      </Link>
    );
  }

  return (
    <button type={type} className={classes} disabled={disabled || loading} aria-busy={loading} {...rest}>
      {content}
    </button>
  );
}
