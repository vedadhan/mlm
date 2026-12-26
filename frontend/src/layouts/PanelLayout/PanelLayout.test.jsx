import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Provider } from 'react-redux';
import { createMemoryRouter, RouterProvider } from 'react-router';

import { ROUTES } from '@/config/constants';
import { ADMIN_NAV, MEMBER_NAV } from '@/layouts/navigation';
import fakeApi, { ADMIN, MEMBER } from '@/test/fakeApi';
import { makeStore } from '@/store';
import { adminLogin, login } from '@/store/slices/authSlice';

import PanelLayout from './PanelLayout';

async function renderPanel(signIn, nav, homeRoute, url) {
  const store = makeStore();
  await store.dispatch(signIn);
  const layout = <PanelLayout nav={nav} homeRoute={homeRoute} roleLabel="Test" />;
  const router = createMemoryRouter([{ element: layout, children: [{ path: '*', element: null }] }], {
    initialEntries: [url],
  });
  render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  );
}

const renderMember = (url) => renderPanel(login(MEMBER), MEMBER_NAV, ROUTES.MEMBER_DASHBOARD, url);
const group = (name) => screen.getByRole('button', { name });
const openGroups = () =>
  [...screen.getByRole('navigation').querySelectorAll('[aria-expanded="true"]')].map((b) => b.textContent);

describe('panel sidebar', () => {
  beforeEach(() => {
    window.localStorage.clear();
    fakeApi();
    window.scrollTo = () => {};
  });

  it('collapses the open member group when another is clicked', async () => {
    await renderMember(ROUTES.MEMBER_GENEALOGY);
    expect(openGroups()).toEqual(['My Team']);
    await userEvent.click(group('Shopping'));
    expect(openGroups()).toEqual(['Shopping']);
    await userEvent.click(group('Shopping'));
    expect(openGroups()).toEqual([]);
  });

  it('hides a bonus that is switched off', async () => {
    await renderMember(ROUTES.MEMBER_INCOME_REPORT);
    expect(screen.getByRole('link', { name: 'Leadership Bonus' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Global Activation Bonus' })).toBeNull();
  });

  it('does the same in the admin panel', async () => {
    await renderPanel(adminLogin(ADMIN), ADMIN_NAV, ROUTES.ADMIN_DASHBOARD, ROUTES.ADMIN_DASHBOARD);
    await userEvent.click(group('Member'));
    await userEvent.click(group('Payment'));
    expect(openGroups()).toEqual(['Payment']);
  });

  it('keeps the group open after one of its pages is opened', async () => {
    await renderMember(ROUTES.MEMBER_DASHBOARD);
    await userEvent.click(group('Activation'));
    await userEvent.click(screen.getByRole('link', { name: 'Top-up Request' }));
    expect(openGroups()).toEqual(['Activation']);
  });
});
