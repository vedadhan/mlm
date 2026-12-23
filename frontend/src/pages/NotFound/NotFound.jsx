import { Link } from 'react-router';

import { ROUTES } from '@/config/constants';
import useDocumentTitle from '@/hooks/useDocumentTitle';

import styles from './NotFound.module.scss';

export default function NotFound() {
  useDocumentTitle('Page not found');

  return (
    <section className={styles.notFound}>
      <p className={styles.code}>404</p>
      <h1>Page not found</h1>
      <p className="text-muted">The page you are looking for does not exist or has been moved.</p>
      <Link to={ROUTES.HOME}>Go back home</Link>
    </section>
  );
}
