import { isRouteErrorResponse, useRouteError } from 'react-router';

import env from '@/config/env';

import styles from './ErrorPage.module.scss';

// Rendered by the router for errors thrown while rendering/loading a route
export default function ErrorPage() {
  const error = useRouteError();

  const message = isRouteErrorResponse(error)
    ? `${error.status} ${error.statusText}`
    : 'An unexpected error occurred.';

  if (env.isDev) {
    console.error(error);
  }

  return (
    <div className={styles.errorPage} role="alert">
      <h1>Something went wrong</h1>
      <p className="text-muted">{message}</p>
      {env.isDev && error instanceof Error && <pre className={styles.stack}>{error.stack}</pre>}
      <button type="button" className={styles.reload} onClick={() => window.location.reload()}>
        Reload page
      </button>
    </div>
  );
}
