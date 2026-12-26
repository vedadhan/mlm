import { STORAGE_KEYS } from '@/config/constants';
import fakeApi, { ADMIN, MEMBER } from '@/test/fakeApi';
import storage from '@/utils/storage';

import { api } from './api';
import { makeStore } from './index';
import { adminLogin, login, logout, signOut } from './slices/authSlice';
import { addToCart, selectCartSummary, setQty } from './slices/cartSlice';
import { selectToasts, showToast } from './slices/toastSlice';
import { toggleSidebar } from './slices/uiSlice';

const product = { id: 'p1', name: 'Tulsi Drops', mrp: 300, dp: 200, bv: 50 };

beforeEach(() => {
  window.localStorage.clear();
  fakeApi();
});

describe('auth slice', () => {
  it('stores the session and token on login and clears them on logout', async () => {
    const store = makeStore();
    await store.dispatch(login(MEMBER)).unwrap();
    expect(store.getState().auth.session.user.id).toBe(MEMBER.userId);
    expect(storage.get(STORAGE_KEYS.AUTH_TOKEN)).toBe(store.getState().auth.session.token);

    const calls = fakeApi();
    store.dispatch(signOut());
    expect(store.getState().auth.session).toBeNull();
    expect(storage.get(STORAGE_KEYS.AUTH_TOKEN)).toBeNull();
    await vi.waitFor(() => expect(calls[0]?.endpoint).toBe('POST /auth/logout'));
    expect(calls[0].headers.get('Authorization')).toBe(`Bearer token-of-${MEMBER.userId}`);
  });

  it('rejects with the API error so pages can show the message', async () => {
    const store = makeStore();
    await expect(store.dispatch(login({ ...MEMBER, password: 'nope' })).unwrap()).rejects.toMatchObject({
      status: 401,
      message: 'Invalid Member ID or password',
    });
  });
});

describe('cart, toast and ui slices', () => {
  it('adds, merges and removes cart lines and persists them', () => {
    const store = makeStore();
    store.dispatch(addToCart({ product }));
    store.dispatch(addToCart({ product, qty: 2 }));
    expect(selectCartSummary(store.getState())).toMatchObject({ count: 3, totals: { dp: 600, bv: 150 } });
    expect(storage.get(STORAGE_KEYS.CART)).toHaveLength(1);

    store.dispatch(setQty({ productId: 'p1', qty: 0 }));
    expect(store.getState().cart.lines).toEqual([]);
  });

  it('shows a toast and removes it automatically', () => {
    vi.useFakeTimers();
    const store = makeStore();
    store.dispatch(showToast('Saved', 'success'));
    expect(selectToasts(store.getState())).toMatchObject([{ message: 'Saved', type: 'success' }]);
    vi.advanceTimersByTime(4000);
    expect(selectToasts(store.getState())).toEqual([]);
    vi.useRealTimers();
  });

  it('remembers the collapsed sidebar', () => {
    const store = makeStore();
    store.dispatch(toggleSidebar());
    expect(storage.get(STORAGE_KEYS.UI)).toMatchObject({ sidebarCollapsed: true });
    expect(makeStore().getState().ui.sidebarCollapsed).toBe(true);
  });
});

describe('RTK Query cache', () => {
  it('refreshes queries when a mutation invalidates their data', async () => {
    const rewards = [{ id: 'RWD1', status: 'pending' }];
    fakeApi({
      'GET /admin/rewards': () => rewards,
      'POST /admin/rewards/{id}/deliver': () => Object.assign(rewards[0], { status: 'delivered' }),
    });
    const store = makeStore();
    await store.dispatch(adminLogin(ADMIN)).unwrap();

    const sub = store.dispatch(api.endpoints.getRewards.initiate());
    const before = await sub.unwrap();
    const pending = before.find((r) => r.status === 'pending');

    await store
      .dispatch(api.endpoints.deliverReward.initiate({ id: pending.id, remark: 'Courier' }))
      .unwrap();
    // The invalidated query refetches on its own
    await vi.waitFor(() => {
      const { data } = api.endpoints.getRewards.select()(store.getState());
      expect(data.find((r) => r.id === pending.id).status).toBe('delivered');
    });
    sub.unsubscribe();
  });

  it('drops cached data when the signed-in user changes', async () => {
    const store = makeStore();
    await store.dispatch(adminLogin(ADMIN)).unwrap();
    await store.dispatch(api.endpoints.getMembers.initiate()).unwrap();
    expect(Object.keys(store.getState().api.queries)).not.toHaveLength(0);

    store.dispatch(logout());
    expect(store.getState().api.queries).toEqual({});
  });
});
