import { Link } from 'react-router';

import { ROUTES } from '@/config/constants';

import styles from './PageHero.module.scss';

export default function PageHero({ title, text, crumb }) {
  return (
    <section className={styles.hero}>
      <div className={styles.inner}>
        <nav aria-label="Breadcrumb" className={styles.crumbs}>
          <Link to={ROUTES.HOME}>Home</Link>
          <span aria-hidden="true">/</span>
          <span>{crumb ?? title}</span>
        </nav>
        <h1>{title}</h1>
        {text && <p>{text}</p>}
      </div>
    </section>
  );
}
