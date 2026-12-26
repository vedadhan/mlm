import { AUTH_UNAUTHORIZED_EVENT, STORAGE_KEYS } from '@/config/constants';
import activationService from '@/services/activationService';
import adminService from '@/services/adminService';
import authService from '@/services/authService';
import healthService from '@/services/healthService';
import incomeService from '@/services/incomeService';
import memberService from '@/services/memberService';
import shopService from '@/services/shopService';
import supportService from '@/services/supportService';
import teamService from '@/services/teamService';
import walletService from '@/services/walletService';
import fakeApi, { ADMIN, Fail, MEMBER } from '@/test/fakeApi';
import storage from '@/utils/storage';

const ID = MEMBER.userId;
const TRANSFERS = 'POST /members/{memberId}/transfers';
const form = { toId: 'AYU100247', amount: '500', remark: '' };

beforeEach(() => window.localStorage.clear());

describe('services', () => {
  const services = {
    activationService,
    adminService,
    authService,
    healthService,
    incomeService,
    memberService,
    shopService,
    supportService,
    teamService,
    walletService,
  };
  const args = {
    'authService.login': [MEMBER],
    'authService.adminLogin': [ADMIN],
    'authService.logout': ['token'],
    'authService.forgotPassword': [{ userId: ID }],
    'authService.changePassword': [{}],
    'activationService.activate': [ID, {}],
    'memberService.uploadKyc': [ID, 'pan', new File(['x'], 'pan.pdf')],
    'shopService.getProducts': [{}],
    'shopService.getProduct': ['p101'],
    'supportService.createTicket': [ID, {}],
    'supportService.sendEnquiry': [{}],
    'walletService.convertToTopup': [ID, {}],
    'walletService.requestFund': [ID, {}],
    'walletService.transfer': [ID, {}],
    'walletService.withdraw': [ID, {}],
    'adminService.createMember': [{}, {}],
    'adminService.saveMaster': ['banks', {}],
    'adminService.toggleMaster': ['banks', 'BNK1'],
    'adminService.saveProduct': [{ name: 'New' }],
    'adminService.toggleProduct': ['p101'],
    'adminService.reviewWithdrawal': ['WDR1', {}],
  };
  const functions = Object.entries(services).flatMap(([name, service]) =>
    Object.keys(service).map((key) => [`${name}.${key}`, service[key]]),
  );

  it.each(functions)('%s calls an endpoint of the backend', async (name, run) => {
    const calls = fakeApi();
    // Unknown IDs answer 404, which is fine here; an unknown endpoint is not
    const error = await run(...(args[name] ?? [ID, 'active'])).then(
      () => null,
      (reason) => reason,
    );
    expect([undefined, 404]).toContain(error?.status);
    expect(calls).toHaveLength(1);
    expect(calls[0].url).not.toMatch(/undefined|null/);
  });

  it('updates a product or master that exists and creates one that does not', async () => {
    const calls = fakeApi();
    await adminService.saveProduct({ id: 'p101', version: 3 });
    await adminService.saveMaster('banks', { id: 'BNK1' });
    expect(calls.map((c) => `${c.method} ${c.url}`)).toEqual([
      'PUT /admin/products/p101',
      'PUT /admin/masters/banks/BNK1',
    ]);
    expect(calls[0].body.version).toBe(3);
  });

  it('sends a KYC document as a file, not as JSON', async () => {
    const calls = fakeApi();
    await memberService.uploadKyc(ID, 'pan', new File(['x'], 'pan.pdf'));
    expect(calls[0].body).toBeInstanceOf(FormData);
    expect(calls[0].body.get('file').name).toBe('pan.pdf');
    expect(String(calls[0].headers.get('Content-Type') ?? '')).not.toContain('json');
  });

  it('escapes IDs typed by the user', async () => {
    const calls = fakeApi({ 'GET /members/{memberId}/lookup': () => ({}) });
    await teamService.lookupMember('../admin?x');
    expect(calls[0].url).toBe('/members/..%2Fadmin%3Fx/lookup');
  });
});

describe('money requests', () => {
  const keys = (calls) => calls.map((c) => c.headers.get('Idempotency-Key'));

  it('repeats the key after a lost connection, and uses a new one after an answer', async () => {
    let online = false;
    const calls = fakeApi({
      [TRANSFERS]: () => {
        if (!online) throw new Error('offline');
        return { id: 'TRF1' };
      },
    });
    await expect(walletService.transfer(ID, form)).rejects.toMatchObject({ status: 0, isNetworkError: true });
    online = true;
    await walletService.transfer(ID, form);
    await walletService.transfer(ID, form);
    const [first, retry, next] = keys(calls);
    expect(first).toBeTruthy();
    expect(retry).toBe(first);
    expect(next).not.toBe(first);
  });

  it('uses a new key after the request was refused or changed', async () => {
    const calls = fakeApi({ [TRANSFERS]: () => new Fail(422, 'Insufficient wallet balance') });
    await expect(walletService.transfer(ID, form)).rejects.toMatchObject({
      status: 422,
      message: 'Insufficient wallet balance',
    });
    await walletService.transfer(ID, form).catch(() => {});
    await walletService.transfer(ID, { ...form, amount: 400 }).catch(() => {});
    expect(new Set(keys(calls)).size).toBe(3);
  });
});

describe('session', () => {
  it('sends the token, and signs out on a 401', async () => {
    storage.set(STORAGE_KEYS.AUTH_TOKEN, 'abc');
    const calls = fakeApi({
      'GET /members/{memberId}/wallet': () => new Fail(401, 'Your session has expired'),
    });
    const signedOut = vi.fn();
    window.addEventListener(AUTH_UNAUTHORIZED_EVENT, signedOut);
    await expect(walletService.getSummary(ID)).rejects.toMatchObject({ status: 401 });
    expect(calls[0].headers.get('Authorization')).toBe('Bearer abc');
    expect(signedOut).toHaveBeenCalledTimes(1);

    await authService.login({ ...MEMBER, password: 'nope' }).catch(() => {});
    expect(signedOut).toHaveBeenCalledTimes(1);
    window.removeEventListener(AUTH_UNAUTHORIZED_EVENT, signedOut);
  });
});
