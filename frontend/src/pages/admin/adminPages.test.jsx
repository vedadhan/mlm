import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import fakeApi from '@/test/fakeApi';
import renderPage from '@/test/renderPage';

import FundRequests from './FundRequests/FundRequests';
import Genealogy from './Genealogy/Genealogy';
import AdminKyc from './Kyc/Kyc';
import LevelDownline from './LevelDownline/LevelDownline';
import Packages from './Packages/Packages';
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

  it('decides about each KYC document separately', async () => {
    const doc = (status, remark = null) => ({ status, fileName: 'scan.png', updatedAt: null, remark });
    const missing = { status: 'not_uploaded', fileName: null, updatedAt: null, remark: null };
    let member = {
      id: 'AYU1',
      name: 'Two Docs',
      kycStatus: 'pending',
      kyc: { aadhaar: doc('pending'), pan: doc('pending'), bank: missing },
    };
    const calls = fakeApi({
      'GET /admin/kyc': () => [member],
      'PUT /admin/kyc/{memberId}': ({ body }) => {
        const kyc = { ...member.kyc, [body.documentId]: doc(body.status, body.remark) };
        const waiting = Object.values(kyc).some((d) => d.status === 'pending');
        member = { ...member, kyc, kycStatus: waiting ? 'pending' : 'rejected' };
        return member;
      },
    });
    await renderPage(AdminKyc, 'admin');
    expect(await screen.findByText('Not uploaded')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Review' }));
    await userEvent.click((await screen.findAllByRole('button', { name: 'Review' }))[0]);
    expect(await dialog().findByRole('img')).toHaveAttribute('src', 'blob:picture');
    await userEvent.click(dialog().getByRole('tab', { name: 'Bank Passbook' }));
    expect(dialog().getByText('Bank Passbook is not uploaded yet')).toBeInTheDocument();
    expect(dialog().queryByRole('button', { name: /^Approve/ })).toBeNull();

    await userEvent.click(dialog().getByRole('tab', { name: 'Aadhaar Card' }));
    expect(dialog().getByRole('button', { name: 'Reject Aadhaar Card' })).toBeDisabled();
    await userEvent.click(dialog().getByRole('button', { name: 'Approve Aadhaar Card' }));
    // The dialog moves on to the next waiting document
    await userEvent.type(await dialog().findByLabelText(/Remark/), 'Blurred');
    await userEvent.click(await dialog().findByRole('button', { name: 'Reject PAN Card' }));
    await waitFor(() =>
      expect(bodyOf(calls, 'PUT /admin/kyc/{memberId}')).toEqual([
        { documentId: 'aadhaar', status: 'approved', remark: null },
        { documentId: 'pan', status: 'rejected', remark: 'Blurred' },
      ]),
    );
    await waitFor(() => expect(document.querySelector('dialog[open]')).toBeNull());
  });

  it('keeps a partly approved member under Approved', async () => {
    const doc = (status) => ({ status, fileName: `${status}.pdf`, updatedAt: null, remark: null });
    const missing = { status: 'not_uploaded', fileName: null, updatedAt: null, remark: null };
    fakeApi({
      'GET /admin/kyc': () => [
        {
          id: 'AYU1',
          name: 'Part Done',
          kycStatus: 'partial',
          kyc: { aadhaar: doc('approved'), pan: missing, bank: missing },
        },
      ],
    });
    await renderPage(AdminKyc, 'admin');
    await userEvent.click(await screen.findByRole('tab', { name: /Approved/ }));
    expect(await screen.findByText('Part Done')).toBeInTheDocument();
    expect(screen.getByText('Partly approved')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'View' }));
    expect(await dialog().findByText(/approved.pdf/)).toBeInTheDocument();
    expect(dialog().queryByRole('button', { name: /^Approve/ })).toBeNull();
  });

  it('sets the contents and the weekly cap of a package', async () => {
    const calls = fakeApi();
    await renderPage(Packages, 'admin');
    await userEvent.click((await screen.findAllByRole('button', { name: 'Edit' }))[0]);
    const cap = dialog().getByLabelText(/Weekly matching cap/);
    await userEvent.clear(cap);
    await userEvent.type(cap, '6000');
    await userEvent.click(dialog().getByRole('button', { name: 'Add product' }));
    await userEvent.click(dialog().getByRole('button', { name: 'Save package' }));
    expect(dialog().getByRole('alert')).toHaveTextContent('Choose a product');
    await userEvent.selectOptions(dialog().getAllByLabelText('Product')[1], 'p101');
    await userEvent.click(dialog().getByRole('button', { name: 'Save package' }));
    await waitFor(() =>
      expect(bodyOf(calls, 'PUT /admin/packages/{id}')[0]).toMatchObject({
        amount: 2500,
        weeklyCap: 6000,
        active: true,
        items: [
          { productId: 'p102', qty: 2 },
          { productId: 'p101', qty: 1 },
        ],
      }),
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
