import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Provider } from 'react-redux';
import { createMemoryRouter, RouterProvider } from 'react-router';

import fakeApi, { MEMBER } from '@/test/fakeApi';
import { makeStore } from '@/store';

import Register from './Register';

function renderRegister(url = '/register') {
  const router = createMemoryRouter([{ path: '*', element: <Register /> }], { initialEntries: [url] });
  render(
    <Provider store={makeStore()}>
      <RouterProvider router={router} />
    </Provider>,
  );
}

const joinBy = () => screen.getByLabelText(/Join by sponsor/);
const sponsorId = () => screen.queryByLabelText(/Sponsor \/ Referral ID/);

describe('register: join by sponsor', () => {
  beforeEach(() => {
    window.localStorage.clear();
    fakeApi();
  });

  it('asks for the sponsor ID only on Yes and fills in the matching name', async () => {
    renderRegister();
    expect(sponsorId()).not.toBeInTheDocument();

    await userEvent.selectOptions(joinBy(), 'yes');
    await userEvent.type(sponsorId(), MEMBER.userId);
    const name = 'Arjun Mehta';
    await waitFor(() => expect(screen.getByLabelText('Sponsor name')).toHaveValue(name));

    await userEvent.selectOptions(joinBy(), 'no');
    expect(sponsorId()).not.toBeInTheDocument();
    expect(screen.getByText(/directly under the company/)).toBeInTheDocument();
  });

  it('requires the choice, and the sponsor ID once Yes is chosen', async () => {
    renderRegister();
    const submit = document.querySelector('button[type="submit"]');
    await userEvent.click(submit);
    expect(screen.getByText('Select Yes or No', { selector: '[role="alert"]' })).toBeInTheDocument();

    await userEvent.selectOptions(joinBy(), 'yes');
    await userEvent.click(submit);
    expect(screen.getByText('Enter the Sponsor / Referral ID')).toBeInTheDocument();
  });

  it('opens referral links with the sponsor already selected', async () => {
    renderRegister(`/register?sponsor=${MEMBER.userId}&position=left`);
    expect(joinBy()).toHaveValue('yes');
    expect(sponsorId()).toHaveValue(MEMBER.userId);
  });
});
