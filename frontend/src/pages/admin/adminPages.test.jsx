import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import fakeApi from '@/test/fakeApi';
import renderPage from '@/test/renderPage';

import FundRequests from './FundRequests/FundRequests';
import Genealogy from './Genealogy/Genealogy';
import AdminKyc from './Kyc/Kyc';
import LevelDownline from './LevelDownline/LevelDownline';
import Withdrawals from './Withdrawals/Withdrawals';

const bodyOf = (calls, endpoint) => calls.filter((c) => c.endpoint === endpoint).map((c) => c.body);
const dialog = () => within(document.querySelector('dialog[open]'));

describe('admin pages', () => {
  beforeEach(() => {
    window.localStorage.clear();
    // jsdom has no modal dialogs or object URLs
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.open = true;
    };
    HTMLDialogElement.prototype.close = function close() {
      this.open = false;
    };
    URL.createObjectURL = () => 'blob:picture';
    URL.revokeObjectURL = () => {};
  });

  it('pays a withdrawal with the bank reference, after showing the account', async () => {
    const calls = fakeApi({
      'GET /admin/withdrawals': () => [
        {
          id: 'WDR1',
          memberId: 'AYU1',
          memberName: 'Asha Rai',
          amount: 1000,
          charges: 50,
          net: 950,
          status: 'pending',
          bank: {
            accountName: 'Asha Rai',
            accountNumber: '123456789012',
            ifsc: 'HDFC0001234',
            bankName: 'HDFC',
          },
        },
      ],
      'PUT /admin/withdrawals/{id}/review': () => ({}),
    });
    await renderPage(Withdrawals, 'admin');
    await userEvent.click(await screen.findByRole('button', { name: 'Pay' }));
    expect(dialog().getByText('123456789012')).toBeInTheDocument();
    expect(dialog().getByRole('button', { name: 'Mark as paid' })).toBeDisabled();
    await userEvent.type(dialog().getByLabelText(/Bank reference/), 'HDFC123');
    await userEvent.click(dialog().getByRole('button', { name: 'Mark as paid' }));
    await waitFor(() =>
      expect(bodyOf(calls, 'PUT /admin/withdrawals/{id}/review')).toEqual([
        { status: 'approved', remark: null, utr: 'HDFC123' },
      ]),
    );
  });

  it('rejects a fund request with a reason', async () => {
    const calls = fakeApi();
    await renderPage(FundRequests, 'admin');
    await userEvent.click((await screen.findAllByRole('button', { name: 'Reject' }))[0]);
    await userEvent.type(dialog().getByLabelText(/Reason/), 'Not received');
    await userEvent.click(dialog().getByRole('button', { name: 'Reject request' }));
    await waitFor(() =>
      expect(bodyOf(calls, 'PUT /admin/fund-requests/{id}/review')).toEqual([
        { status: 'rejected', remark: 'Not received' },
      ]),
    );
  });

  it('shows the uploaded document before a KYC decision', async () => {
    const calls = fakeApi();
    await renderPage(AdminKyc, 'admin');
    await userEvent.click((await screen.findAllByRole('button', { name: 'Review' }))[0]);
    expect(await dialog().findByRole('img')).toHaveAttribute('src', 'blob:picture');
    expect(dialog().getByRole('button', { name: 'Reject' })).toBeDisabled();
    await userEvent.click(dialog().getByRole('button', { name: 'Approve' }));
    await waitFor(() =>
      expect(bodyOf(calls, 'PUT /admin/kyc/{memberId}')).toEqual([{ status: 'approved', remark: null }]),
    );
  });

  it('opens the largest tree and downline first', async () => {
    const calls = fakeApi({
      'GET /admin/genealogy/roots': () => [{ id: 'AYU9', name: 'Top', size: 5 }],
      'GET /admin/genealogy/{memberId}/levels': () => ({ member: { id: 'AYU9', name: 'Top' }, levels: [] }),
    });
    await renderPage(Genealogy, 'admin');
    await screen.findByRole('button', { name: /View this member's tree/ });
    await renderPage(LevelDownline, 'admin');
    expect(await screen.findByText('Downline of Top (AYU9)')).toBeInTheDocument();
    expect(calls.filter((c) => c.params.memberId).every((c) => c.params.memberId === 'AYU9')).toBe(true);
  });
});
