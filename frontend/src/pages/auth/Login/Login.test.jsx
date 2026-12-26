import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Provider } from 'react-redux';
import { createMemoryRouter, RouterProvider } from 'react-router';

import { ROUTES } from '@/config/constants';
import fakeApi, { MEMBER } from '@/test/fakeApi';
import { makeStore } from '@/store';

import Login from './Login';

function renderLogin() {
  const router = createMemoryRouter(
    [
      { path: ROUTES.LOGIN, element: <Login /> },
      { path: ROUTES.MEMBER_DASHBOARD, element: <h1>Member dashboard</h1> },
    ],
    { initialEntries: [ROUTES.LOGIN] },
  );
  render(
    <Provider store={makeStore()}>
      <RouterProvider router={router} />
    </Provider>,
  );
}

describe('Login', () => {
  beforeEach(() => {
    window.localStorage.clear();
    fakeApi();
  });

  it('rejects wrong credentials', async () => {
    renderLogin();
    await userEvent.type(screen.getByLabelText(/Member ID or Email/), MEMBER.userId);
    await userEvent.type(screen.getByLabelText(/^Password/), 'wrong-password');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid Member ID or password');
  });

  it('signs a member in and opens the dashboard', async () => {
    renderLogin();
    await userEvent.type(screen.getByLabelText(/Member ID or Email/), MEMBER.userId);
    await userEvent.type(screen.getByLabelText(/^Password/), MEMBER.password);
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Member dashboard' })).toBeInTheDocument();
    expect(document.title).toBe('Member Login | Ayuvexa Lifecare');
  });
});
