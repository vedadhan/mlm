// Turns public pages into HTML at build time (see seoPlugin.js). Never part of the browser bundle.
import { renderToString } from 'react-dom/server';
import { Provider } from 'react-redux';
import { createStaticHandler, createStaticRouter, StaticRouterProvider } from 'react-router';

import routes from '@/routes/routes';
import { makeStore } from '@/store';
import { api } from '@/store/api';
import pageQueries from '@/store/pageQueries';

const find = {
  getConfig: ({ config }) => config,
  getProducts: ({ products }, { bestSeller }) =>
    bestSeller ? products.filter((product) => product.bestSeller) : products,
  getProduct: ({ products }, id) => products.find((product) => product.id === id),
};

// data: { config, products } from the API, or null to leave those parts of the page loading
export async function render(path, data) {
  const store = makeStore();
  if (data) {
    await Promise.all(
      pageQueries(path).map(([endpoint, arg]) =>
        store.dispatch(api.util.upsertQueryData(endpoint, arg, find[endpoint](data, arg))),
      ),
    );
  }
  const { query, dataRoutes } = createStaticHandler(routes);
  const context = await query(new Request(`http://localhost${path}`));
  if (context instanceof Response || context.errors) throw new Error(`${path} could not be rendered`);

  const html = renderToString(
    <Provider store={store}>
      <StaticRouterProvider
        router={createStaticRouter(dataRoutes, context)}
        context={context}
        hydrate={false}
      />
    </Provider>,
  );
  store.dispatch(api.util.resetApiState());
  return html;
}
