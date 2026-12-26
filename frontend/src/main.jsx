import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';

import '@fontsource-variable/inter/index.css';
import '@fontsource-variable/playfair-display/index.css';
import '@/styles/main.scss';
import App from '@/App';
import router from '@/routes';
import store from '@/store';
import { api } from '@/store/api';
import pageQueries from '@/store/pageQueries';

const MAX_WAIT_MS = 1500;
const container = document.getElementById('root');

const routerReady = () =>
  new Promise((resolve) => {
    if (router.state.initialized) {
      resolve();
      return;
    }
    const stop = router.subscribe((state) => {
      if (!state.initialized) return;
      stop();
      resolve();
    });
  });

// Public pages arrive as finished HTML (seoPlugin.js). It stays on screen, with working links, until the app can
// show the same page, so that visitors do not see it replaced by a loading spinner.
async function pageReady() {
  const { pathname, search } = window.location;
  const queries = pageQueries(pathname, new URLSearchParams(search)).map(([endpoint, arg]) =>
    store.dispatch(api.endpoints[endpoint].initiate(arg, { subscribe: false })),
  );
  const timeout = new Promise((resolve) => {
    setTimeout(resolve, MAX_WAIT_MS);
  });
  await Promise.all([routerReady(), Promise.race([Promise.allSettled(queries), timeout])]);
}

if (container.hasChildNodes()) await pageReady();

createRoot(container).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
