import { render } from '@testing-library/react';
import { Provider } from 'react-redux';
import { createMemoryRouter, RouterProvider } from 'react-router';

import { makeStore } from '@/store';
import { adminLogin, login } from '@/store/slices/authSlice';

import { ADMIN, MEMBER } from './fakeApi';

// Renders a page with the real store, signed in as `role` ("member" or "admin"). Call fakeApi() first.
export default async function renderPage(Page, role) {
  const store = makeStore();
  await store.dispatch(role === 'admin' ? adminLogin(ADMIN) : login(MEMBER)).unwrap();
  const router = createMemoryRouter([{ path: '*', element: <Page /> }]);
  render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  );
  return { store, router };
}
