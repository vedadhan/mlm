import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import fakeApi from '@/test/fakeApi';
import renderPage from '@/test/renderPage';
import { addToCart } from '@/store/slices/cartSlice';

import ActivateId from './ActivateId/ActivateId';
import Cart from './Cart/Cart';
import Dashboard from './Dashboard/Dashboard';
import IdCard from './IdCard/IdCard';
import IncomeToTopup from './IncomeToTopup/IncomeToTopup';
import Kyc from './Kyc/Kyc';
import ShoppingWallet from './ShoppingWallet/ShoppingWallet';
import TopupWallet from './TopupWallet/TopupWallet';
import Withdraw from './Withdraw/Withdraw';

const bodyOf = (calls, endpoint) => calls.filter((c) => c.endpoint === endpoint).map((c) => c.body);

describe('member pages', () => {
  beforeEach(() => window.localStorage.clear());

  it('tells the member which documents are open and why one was rejected', async () => {
    const pan = { status: 'rejected', fileName: 'pan.png', updatedAt: null, remark: 'Not readable' };
    fakeApi({
      'GET /members/{memberId}': () => ({
        id: 'AYU100245',
        kycStatus: 'rejected',
        kyc: { pan, bank: { status: 'pending', fileName: 'b.png' } },
      }),
    });
    await renderPage(Kyc, 'member');
    expect(await screen.findByText(/Reason: Not readable\./)).toBeInTheDocument();
    const summary = screen.getByRole('status');
    expect(summary).toHaveTextContent('Still to upload: Aadhaar Card');
    expect(summary).toHaveTextContent('Rejected, to upload again: PAN Card');
    expect(summary).toHaveTextContent('Waiting for approval: Bank Passbook');
  });

  it('shows the dashboard tiles and referral links', async () => {
    fakeApi();
    await renderPage(Dashboard, 'member');
    expect(await screen.findByText('Top-up wallet')).toBeInTheDocument();
    for (const label of ['Joining date', 'Paid team', 'Free direct', 'Net income', 'Matched BV']) {
      expect(screen.getByText(label)).toBeInTheDocument();
    }
    expect(screen.getByRole('button', { name: /Copy left link/ })).toBeInTheDocument();
  });

  it('activates a free downline ID with a package from the API', async () => {
    let free = [
      { id: 'AYU100258', name: 'Asha Rai', position: 'left', status: 'inactive' },
      { id: 'AYU100259', name: 'Ravi Das', position: 'right', status: 'inactive' },
    ];
    const calls = fakeApi({
      'GET /members/{memberId}/activatable': () => free,
      'GET /members/{memberId}/topup-wallet': () => ({ balance: 5000 }),
      'POST /members/{memberId}/activations': ({ body }) => {
        free = free.filter((m) => m.id !== body.targetId);
        return { id: 'ACT1' };
      },
    });
    await renderPage(ActivateId, 'member');
    await userEvent.click((await screen.findAllByRole('button', { name: 'Select' }))[0]);
    await userEvent.click(screen.getByRole('radio', { name: /Family Care Kit/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Activate ID' }));
    expect(await screen.findByText('1 members waiting for activation')).toBeInTheDocument();
    expect(bodyOf(calls, 'POST /members/{memberId}/activations')).toEqual([
      { targetId: 'AYU100258', packageId: 'family' },
    ]);
  });

  it('does not offer a withdrawal while the charges are unknown', async () => {
    fakeApi({
      'GET /config': () => {
        throw new Error('offline');
      },
    });
    await renderPage(Withdraw, 'member');
    expect(await screen.findByText('Could not load the withdrawal rules')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Request withdrawal' })).not.toBeInTheDocument();
  });

  it('uploads the chosen KYC file', async () => {
    const calls = fakeApi();
    await renderPage(Kyc, 'member');
    const file = new File(['x'], 'passbook.jpg', { type: 'image/jpeg' });
    await userEvent.upload(await screen.findByLabelText(/Bank Passbook/), file);
    await waitFor(() =>
      expect(bodyOf(calls, 'POST /members/{memberId}/kyc/{documentId}')[0]?.get('file').name).toBe(file.name),
    );
  });

  it('shows the shopping wallet and its rules', async () => {
    fakeApi();
    await renderPage(ShoppingWallet, 'member');
    expect(await screen.findByText('Product purchase ORD7102')).toBeInTheDocument();
    expect(await screen.findByText(/Pays up to 50% of your own order/)).toBeInTheDocument();
  });

  it('renders the top-up statement, income transfer and ID card', async () => {
    fakeApi();
    await renderPage(TopupWallet, 'member');
    expect((await screen.findAllByText(/Fund added via/)).length).toBeGreaterThan(0);

    await renderPage(IncomeToTopup, 'member');
    expect(await screen.findByText('CNV401')).toBeInTheDocument();

    await renderPage(IdCard, 'member');
    expect(await screen.findByText('Independent Distributor')).toBeInTheDocument();
  });
});

describe('checkout', () => {
  const CREATE = 'POST /payments/create-order';
  const VERIFY = 'POST /payments/verify';
  const online = (values) => ({
    id: 'ORD1',
    status: 'pending',
    razorpayOrderId: 'order_1',
    keyId: 'rzp_test',
    amount: 84000,
    currency: 'INR',
    expiresAt: new Date(Date.now() + 900_000).toISOString(),
    mock: false,
    ...values,
  });
  const paid = { razorpay_order_id: 'order_1', razorpay_payment_id: 'pay_1', razorpay_signature: 'sig' };

  // Two of p102 at an outdated price; the API says DP 420
  async function openCart(overrides) {
    const calls = fakeApi({ 'GET /members/{memberId}/wallet': () => ({ balance: 1000 }), ...overrides });
    const { store, router } = await renderPage(Cart, 'member');
    store.dispatch(
      addToCart({
        product: { id: 'p102', name: 'Tonic', category: 'health-care', mrp: 1, dp: 1, bv: 1 },
        qty: 2,
      }),
    );
    const place = await screen.findByRole('button', { name: /Place order · ₹840/ });
    return { calls, store, router, place };
  }
  const fakeRazorpay = (onOpen) => {
    window.Razorpay = vi.fn(function construct(options) {
      return { open: () => onOpen(options) };
    });
  };
  const lines = (store) => store.getState().cart.lines;
  const payBy = (label) => userEvent.selectOptions(screen.getByLabelText('Payment mode'), label);

  beforeEach(() => {
    window.localStorage.clear();
    delete window.Razorpay;
    // Pretends that Razorpay's script has loaded
    vi.spyOn(document.head, 'append').mockImplementation((script) => script.onload());
  });
  afterEach(() => vi.restoreAllMocks());

  it('pays from the wallet at the current price and empties the cart', async () => {
    const { calls, store, router, place } = await openCart({
      [CREATE]: () => ({ id: 'ORD1', status: 'processing', razorpayOrderId: null }),
    });
    await userEvent.click(place);
    await waitFor(() => expect(router.state.location.pathname).toBe('/member/orders'));
    expect(bodyOf(calls, CREATE)[0]).toMatchObject({
      items: [{ productId: 'p102', qty: 2 }],
      paymentMethod: 'WALLET',
    });
    expect(bodyOf(calls, VERIFY)).toEqual([]);
    expect(lines(store)).toEqual([]);
  });

  it('pays part from the shopping wallet, up to the limit', async () => {
    const { calls, store, place } = await openCart({
      'GET /members/{memberId}/shopping-wallet': () => ({ balance: 500 }),
      [CREATE]: () => ({ id: 'ORD1', status: 'processing', razorpayOrderId: null }),
    });
    const field = await screen.findByLabelText(/Use shopping wallet/);
    await userEvent.type(field, '421');
    expect(screen.getByText('At most ₹420 of this order')).toBeInTheDocument();
    expect(place).toBeDisabled();
    await userEvent.clear(field);
    await userEvent.type(field, '400');
    expect(place).toHaveTextContent('₹440');
    await userEvent.click(place);
    await waitFor(() => expect(lines(store)).toEqual([]));
    expect(bodyOf(calls, CREATE)[0]).toMatchObject({ paymentMethod: 'WALLET', shoppingAmount: 400 });
  });

  it('pays part online and verifies what Razorpay returned', async () => {
    let options;
    fakeRazorpay((given) => {
      options = given;
      given.handler(paid);
    });
    const { calls, store, place } = await openCart({
      [CREATE]: () => online(),
      [VERIFY]: () => ({ id: 'ORD1', status: 'processing' }),
    });
    await payBy('Income wallet + online');
    expect(place).toBeDisabled();
    await userEvent.type(screen.getByLabelText(/Amount from income wallet/), '840');
    expect(screen.getByText('Leave at least ₹1 to pay online')).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText(/Amount from income wallet/));
    await userEvent.type(screen.getByLabelText(/Amount from income wallet/), '100');
    await userEvent.click(place);
    await waitFor(() => expect(lines(store)).toEqual([]));
    expect(bodyOf(calls, CREATE)[0]).toMatchObject({
      paymentMethod: 'WALLET_PLUS_RAZORPAY',
      walletAmount: 100,
    });
    expect(options).toMatchObject({ key: 'rzp_test', order_id: 'order_1', amount: 84000 });
    expect(bodyOf(calls, VERIFY)).toEqual([paid]);
  });

  it('keeps the cart when the payment window is closed, and pays the same order next time', async () => {
    let finish = (options) => options.modal.ondismiss();
    fakeRazorpay((options) => finish(options));
    const { calls, store, place } = await openCart({
      [CREATE]: () => online(),
      [VERIFY]: () => ({ id: 'ORD1', status: 'processing' }),
    });
    await payBy('Card / UPI / Netbanking');
    await userEvent.click(place);
    await waitFor(() =>
      expect(store.getState().toast.items[0]?.message).toMatch(/Payment was not completed/),
    );
    expect(lines(store)).toHaveLength(1);

    finish = (options) => options.handler(paid);
    await userEvent.click(place);
    await waitFor(() => expect(lines(store)).toEqual([]));
    expect(bodyOf(calls, CREATE)).toHaveLength(1);
  });

  it('uses the test payment of a backend without Razorpay', async () => {
    const { calls, store, place } = await openCart({
      [CREATE]: () => online({ mock: true, mockPayment: paid }),
      [VERIFY]: () => ({ id: 'ORD1', status: 'processing' }),
    });
    await payBy('Card / UPI / Netbanking');
    await userEvent.click(place);
    await waitFor(() => expect(lines(store)).toEqual([]));
    expect(bodyOf(calls, VERIFY)).toEqual([paid]);
  });
});
