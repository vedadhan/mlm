import { matchPath } from 'react-router';

import { ROUTES } from '@/config/constants';

// The data each public page shows, as [endpoint, argument]. The arguments must equal those in the pages.
// Used to fill the pages at build time (entry-server.jsx) and to load them before they are shown (main.jsx).
export default function pageQueries(pathname, params = new URLSearchParams()) {
  const queries = [['getConfig', undefined]];
  const product = matchPath(ROUTES.PRODUCT_DETAIL, pathname);
  if (pathname === ROUTES.HOME) queries.push(['getProducts', { bestSeller: true }]);
  if (pathname === ROUTES.PRODUCTS) {
    queries.push(['getProducts', { category: params.get('category') ?? '', q: params.get('q') ?? '' }]);
  }
  if (product) queries.push(['getProduct', product.params.productId]);
  return queries;
}
