import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Provider } from 'react-redux';
import { createMemoryRouter, RouterProvider } from 'react-router';

import { DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD } from '@/mocks/db';
import { makeStore } from '@/store';
import { login } from '@/store/slices/authSlice';

import ActivateId from './ActivateId/ActivateId';
import Dashboard from './Dashboard/Dashboard';
import IdCard from './IdCard/IdCard';
import IncomeToTopup from './IncomeToTopup/IncomeToTopup';
import TopupWallet from './TopupWallet/TopupWallet';

// Renders a member page with the real store and mock API, signed in as the demo member
async function renderAsMember(Page) {
  const store = makeStore();
  await store.dispatch(login({ userId: DEMO_MEMBER_ID, password: DEMO_MEMBER_PASSWORD }));
  const router = createMemoryRouter([{ path: '*', element: <Page /> }]);
  render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  );
}

describe('member pages', () => {
  beforeEach(() => window.localStorage.clear());

  it('shows the dashboard tiles and referral links', async () => {
    await renderAsMember(Dashboard);
    expect(await screen.findByText('Top-up wallet')).toBeInTheDocument();
    for (const label of ['Joining date', 'Paid team', 'Free direct', 'Net income', 'Matched BV']) {
      expect(screen.getByText(label)).toBeInTheDocument();
    }
    expect(screen.getByRole('button', { name: /Copy left link/ })).toBeInTheDocument();
  });

  it('activates a free downline ID from the top-up wallet', async () => {
    await renderAsMember(ActivateId);
    const [firstSelect] = await screen.findAllByRole('button', { name: 'Select' });
    const waiting = Number(screen.getByText(/members waiting for activation/).textContent.split(' ')[0]);
    await userEvent.click(firstSelect);
    const chosen = screen.getByLabelText(/Member ID to activate/).value;
    expect(chosen).toMatch(/^AYU/);
    await userEvent.click(screen.getByRole('button', { name: 'Activate ID' }));
    // The free-ID list shrinks and the activation shows up in the history
    expect(await screen.findByText(`${waiting - 1} members waiting for activation`)).toBeInTheDocument();
    expect(screen.getAllByText(chosen).length).toBeGreaterThan(0);
  });

  it('renders the top-up statement, income transfer and ID card', async () => {
    await renderAsMember(TopupWallet);
    expect((await screen.findAllByText(/Fund added via/)).length).toBeGreaterThan(0);
    window.localStorage.clear();

    await renderAsMember(IncomeToTopup);
    expect(await screen.findByText('CNV401')).toBeInTheDocument();

    await renderAsMember(IdCard);
    expect(await screen.findByText('Independent Distributor')).toBeInTheDocument();
  });
});
