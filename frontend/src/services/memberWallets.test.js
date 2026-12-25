import { STORAGE_KEYS } from '@/config/constants';
import { packageById } from '@/mocks/company';
import { DEMO_ADMIN, DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD, db } from '@/mocks/db';
import activationService from '@/services/activationService';
import adminService from '@/services/adminService';
import authService from '@/services/authService';
import walletService from '@/services/walletService';
import storage from '@/utils/storage';

const actAs = (session) => storage.set(STORAGE_KEYS.AUTH_TOKEN, session.token);
const asAdmin = async () => actAs(await authService.adminLogin(DEMO_ADMIN));
const asDemoMember = async () =>
  actAs(await authService.login({ userId: DEMO_MEMBER_ID, password: DEMO_MEMBER_PASSWORD }));

const balances = async () => ({
  income: (await walletService.getSummary(DEMO_MEMBER_ID)).balance,
  topup: (await walletService.getTopupSummary(DEMO_MEMBER_ID)).balance,
});

let seq = 0;
async function newDownlineMember() {
  seq += 1;
  await asAdmin();
  const { member } = await adminService.createMember(
    {
      name: `Wallet Tester ${seq}`,
      email: `wallet.tester${seq}@example.com`,
      mobile: `98110${String(10000 + seq).padStart(5, '0')}`,
      sponsorId: DEMO_MEMBER_ID,
      position: 'left',
    },
    { password: 'Start@1234' },
  );
  return member;
}

beforeEach(() => storage.remove(STORAGE_KEYS.AUTH_TOKEN));

describe('income and top-up wallets', () => {
  it('keeps every running balance non-negative in the seeded data', () => {
    expect(db.ledger.every((t) => t.balance >= 0)).toBe(true);
    expect(db.topupLedger.every((t) => t.balance >= 0)).toBe(true);
  });

  it('credits an approved fund request to the top-up wallet, not the income wallet', async () => {
    await asDemoMember();
    const before = await balances();
    const request = await walletService.requestFund(DEMO_MEMBER_ID, {
      amount: 4000,
      mode: 'UPI',
      utr: 'UPI777',
    });

    await asAdmin();
    await adminService.reviewFundRequest(request.id, 'approved');

    await asDemoMember();
    expect(await balances()).toEqual({ income: before.income, topup: before.topup + 4000 });
  });

  it('moves income to the top-up wallet and refuses more than the income balance', async () => {
    await asDemoMember();
    const before = await balances();
    await walletService.convertToTopup(DEMO_MEMBER_ID, { amount: 500 });
    expect(await balances()).toEqual({ income: before.income - 500, topup: before.topup + 500 });
    await expect(
      walletService.convertToTopup(DEMO_MEMBER_ID, { amount: before.income + 1 }),
    ).rejects.toMatchObject({ status: 422 });
  });

  it('pays top-up transfers to other members from the top-up wallet', async () => {
    const receiver = await newDownlineMember();
    await asDemoMember();
    const before = await balances();
    await walletService.transfer(DEMO_MEMBER_ID, { toId: receiver.id, amount: 300, remark: '' });
    expect(await balances()).toEqual({ income: before.income, topup: before.topup - 300 });
  });
});

describe('member ID activation', () => {
  it('activates a free downline ID from the top-up wallet and credits BV upline', async () => {
    const member = await newDownlineMember();
    await asDemoMember();
    const free = await activationService.getActivatable(DEMO_MEMBER_ID);
    expect(free.some((m) => m.id === member.id)).toBe(true);

    const pkg = packageById('starter');
    const before = await balances();
    const leftBefore = db.members.get(DEMO_MEMBER_ID).leftBv;
    const activation = await activationService.activate(DEMO_MEMBER_ID, {
      targetId: member.id.toLowerCase(),
      packageId: pkg.id,
    });

    expect(activation).toMatchObject({ memberId: member.id, paidBy: DEMO_MEMBER_ID, amount: pkg.amount });
    expect(db.members.get(member.id).status).toBe('active');
    expect(db.members.get(DEMO_MEMBER_ID).leftBv).toBe(leftBefore + pkg.bv);
    expect(await balances()).toEqual({ income: before.income, topup: before.topup - pkg.amount });
    expect((await activationService.getMyActivations(DEMO_MEMBER_ID))[0].id).toBe(activation.id);
    await expect(
      activationService.activate(DEMO_MEMBER_ID, { targetId: member.id, packageId: pkg.id }),
    ).rejects.toMatchObject({ status: 409 });
  });

  it('refuses IDs outside the downline and packages the wallet cannot cover', async () => {
    const member = await newDownlineMember();
    const mine = db.subtreeIds(DEMO_MEMBER_ID);
    const outsider = db.allMembers.find((m) => !mine.includes(m.id) && m.status !== 'active');

    await asDemoMember();
    await expect(
      activationService.activate(DEMO_MEMBER_ID, { targetId: outsider.id, packageId: 'starter' }),
    ).rejects.toMatchObject({ status: 403 });

    // Empty the top-up wallet into a transfer, then try the dearest package
    const { topup } = await balances();
    await walletService.transfer(DEMO_MEMBER_ID, { toId: member.id, amount: topup, remark: '' });
    await expect(
      activationService.activate(DEMO_MEMBER_ID, { targetId: member.id, packageId: 'premium' }),
    ).rejects.toMatchObject({ status: 422 });
  });
});
