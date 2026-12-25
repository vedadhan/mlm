import { STORAGE_KEYS } from '@/config/constants';
import { COMPANY_ID, DEMO_ADMIN, DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD } from '@/mocks/db';
import adminService from '@/services/adminService';
import authService from '@/services/authService';
import incomeService from '@/services/incomeService';
import memberService from '@/services/memberService';
import walletService from '@/services/walletService';
import storage from '@/utils/storage';

// The services act as the API: they read the bearer token the app stores after login
const actAs = (session) => storage.set(STORAGE_KEYS.AUTH_TOKEN, session.token);
const asAdmin = async () => actAs(await authService.adminLogin(DEMO_ADMIN));
const asDemoMember = async () =>
  actAs(await authService.login({ userId: DEMO_MEMBER_ID, password: DEMO_MEMBER_PASSWORD }));

let seq = 0;
const newProfile = () => {
  seq += 1;
  return {
    name: `Test Member ${seq}`,
    email: `test.member${seq}@example.com`,
    mobile: `98765${String(43210 + seq).padStart(5, '0')}`,
    sponsorId: DEMO_MEMBER_ID,
    position: 'left',
  };
};

async function createMember(login = { password: 'Start@1234', mustChangePassword: true }) {
  await asAdmin();
  return adminService.createMember(newProfile(), login);
}

describe('admin-issued credentials', () => {
  beforeEach(() => storage.remove(STORAGE_KEYS.AUTH_TOKEN));

  it('lets a member sign in only with the credentials the admin created', async () => {
    const { member, credentials } = await createMember();
    expect(credentials).toMatchObject({ memberId: member.id, password: 'Start@1234' });
    expect(member).not.toHaveProperty('password');

    await expect(authService.login({ userId: member.id, password: 'wrong-pass' })).rejects.toMatchObject({
      status: 401,
    });
    const session = await authService.login({ userId: member.id, password: 'Start@1234' });
    expect(session).toMatchObject({ role: 'member', mustChangePassword: true, user: { id: member.id } });
  });

  it('holds a temporary password until the member changes it', async () => {
    const { member } = await createMember();
    actAs(await authService.login({ userId: member.id, password: 'Start@1234' }));

    await expect(walletService.getSummary(member.id)).rejects.toMatchObject({ status: 403 });
    await authService.changePassword({
      memberId: member.id,
      currentPassword: 'Start@1234',
      newPassword: 'Mine@5678',
    });
    expect((await authService.getSession()).mustChangePassword).toBe(false);
    await expect(walletService.getSummary(member.id)).resolves.toMatchObject({ balance: 0 });
  });

  it('auto-generates a password and lets the admin reset it', async () => {
    const { member, credentials } = await createMember({ password: '', mustChangePassword: false });
    expect(credentials.password.length).toBeGreaterThanOrEqual(8);

    const reset = await adminService.resetPassword(member.id, {
      password: 'Reset@999',
      mustChangePassword: false,
    });
    await expect(
      authService.login({ userId: member.id, password: credentials.password }),
    ).rejects.toBeTruthy();
    await expect(authService.login({ userId: member.id, password: reset.password })).resolves.toBeTruthy();
  });

  it('turns public sign-ups into join requests that need admin approval', async () => {
    const profile = newProfile();
    const request = await authService.submitJoinRequest({
      ...profile,
      dob: '1990-01-01',
      gender: 'Male',
      city: 'Lucknow',
      state: 'Uttar Pradesh',
      pincode: '226001',
    });
    expect(request.status).toBe('pending');

    await asAdmin();
    const { member, credentials } = await adminService.approveJoinRequest(request.id, {
      password: 'Join@1234',
      mustChangePassword: true,
    });
    expect(member).toMatchObject({ email: profile.email, sponsorId: DEMO_MEMBER_ID, hasLogin: true });
    await expect(
      authService.login({ userId: profile.email, password: credentials.password }),
    ).resolves.toMatchObject({ user: { id: member.id } });
    await expect(adminService.approveJoinRequest(request.id, {})).rejects.toMatchObject({ status: 409 });
  });
});

describe('joining under the company', () => {
  it('approves a request without a sponsor as a top-level member', async () => {
    const request = await authService.submitJoinRequest({
      ...newProfile(),
      sponsorId: '',
      dob: '1990-01-01',
      gender: 'Male',
      city: 'Lucknow',
      state: 'Uttar Pradesh',
      pincode: '226001',
    });
    expect(request.sponsorId).toBe(COMPANY_ID);

    await asAdmin();
    const { member } = await adminService.approveJoinRequest(request.id, { password: 'Join@1234' });
    expect(member).toMatchObject({ sponsorId: COMPANY_ID, parentId: null });
  });
});

describe('authorization', () => {
  beforeEach(() => storage.remove(STORAGE_KEYS.AUTH_TOKEN));

  it('refuses protected calls without a session', async () => {
    await expect(adminService.getMembers()).rejects.toMatchObject({ status: 401 });
    await expect(memberService.getProfile(DEMO_MEMBER_ID)).rejects.toMatchObject({ status: 401 });
  });

  it('keeps members out of admin features and other members’ data', async () => {
    const { member } = await createMember({ password: 'Other@1234', mustChangePassword: false });
    await asDemoMember();
    await expect(adminService.getMembers()).rejects.toMatchObject({ status: 403 });
    await expect(adminService.createMember(newProfile(), {})).rejects.toMatchObject({ status: 403 });
    await expect(memberService.getProfile(member.id)).rejects.toMatchObject({ status: 403 });
    await expect(memberService.getProfile(DEMO_MEMBER_ID)).resolves.toMatchObject({ id: DEMO_MEMBER_ID });
  });

  it('keeps admins out of member-only actions', async () => {
    await asAdmin();
    await expect(walletService.withdraw(DEMO_MEMBER_ID, { amount: 1000 })).rejects.toMatchObject({
      status: 403,
    });
  });

  it('lets only the admin change bank details', async () => {
    await asDemoMember();
    await expect(
      memberService.updateProfile(DEMO_MEMBER_ID, { bank: { accountNumber: '999' } }),
    ).rejects.toMatchObject({ status: 403 });

    await asAdmin();
    const updated = await adminService.updateMember(DEMO_MEMBER_ID, { bank: { branch: 'Gomti Nagar' } });
    expect(updated.bank.branch).toBe('Gomti Nagar');
  });

  it('applies member restrictions immediately', async () => {
    const { member } = await createMember({ password: 'Limit@1234', mustChangePassword: false });
    actAs(await authService.login({ userId: member.id, password: 'Limit@1234' }));

    await asAdmin();
    await adminService.setRestrictions(member.id, { payout: true, withdrawal: true });
    actAs(await authService.login({ userId: member.id, password: 'Limit@1234' }));
    await expect(incomeService.list(member.id)).rejects.toMatchObject({ status: 403 });
    await expect(walletService.withdraw(member.id, { amount: 1000 })).rejects.toMatchObject({ status: 403 });
    expect((await memberService.getDashboard(member.id)).canViewIncome).toBe(false);

    await asAdmin();
    await adminService.setRestrictions(member.id, { login: true });
    await expect(authService.login({ userId: member.id, password: 'Limit@1234' })).rejects.toMatchObject({
      status: 403,
    });
    actAs({ token: `mock.member.${member.id}` });
    await expect(authService.getSession()).rejects.toMatchObject({ status: 401 });
  });
});
