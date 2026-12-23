import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';

import { ROUTES } from '@/config/constants';
import AuthProvider from '@/context/AuthProvider';
import ToastProvider from '@/context/ToastProvider';
import { DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD } from '@/mocks/db';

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
    <ToastProvider>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </ToastProvider>,
  );
}

describe('Login', () => {
  beforeEach(() => window.localStorage.clear());

  it('rejects wrong credentials', async () => {
    renderLogin();
    await userEvent.type(screen.getByLabelText(/Member ID or Email/), DEMO_MEMBER_ID);
    await userEvent.type(screen.getByLabelText(/^Password/), 'wrong-password');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid Member ID or password');
  });

  it('signs the demo member in and opens the dashboard', async () => {
    renderLogin();
    await userEvent.type(screen.getByLabelText(/Member ID or Email/), DEMO_MEMBER_ID);
    await userEvent.type(screen.getByLabelText(/^Password/), DEMO_MEMBER_PASSWORD);
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Member dashboard' })).toBeInTheDocument();
    expect(document.title).toBe('Member Login | Ayuvexa Lifecare');
  });
});
