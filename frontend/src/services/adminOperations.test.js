import { STORAGE_KEYS } from '@/config/constants';
import { DEMO_ADMIN, DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD, db } from '@/mocks/db';
import adminService from '@/services/adminService';
import authService from '@/services/authService';
import supportService from '@/services/supportService';
import storage from '@/utils/storage';

const actAs = (session) => storage.set(STORAGE_KEYS.AUTH_TOKEN, session.token);
const asAdmin = async () => actAs(await authService.adminLogin(DEMO_ADMIN));
const asDemoMember = async () =>
  actAs(await authService.login({ userId: DEMO_MEMBER_ID, password: DEMO_MEMBER_PASSWORD }));

beforeEach(() => storage.remove(STORAGE_KEYS.AUTH_TOKEN));

describe('admin login', () => {
  it('accepts ADMIN / 12345 with a case-insensitive username', async () => {
    await expect(authService.adminLogin({ username: 'ADMIN', password: '12345' })).resolves.toMatchObject({
      role: 'admin',
    });
    await expect(authService.adminLogin({ username: 'admin', password: '12345' })).resolves.toBeTruthy();
    await expect(authService.adminLogin({ username: 'ADMIN', password: '1234' })).rejects.toMatchObject({
      status: 401,
    });
  });
});

describe('admin operations', () => {
  it('builds the dashboard cards and charts', async () => {
    await asAdmin();
    const data = await adminService.getDashboard();
    expect(data.cards.totalMembers).toBe(db.allMembers.length);
    expect(data.cards.activeMembers + data.cards.inactiveMembers + data.cards.blockedMembers).toBe(
      data.cards.totalMembers,
    );
    expect(data.turnover.month).toHaveLength(6);
    expect(data.turnover.week).toHaveLength(8);
    expect(data.regions.reduce((t, r) => t + r.value, 0)).toBe(data.cards.totalMembers);
  });

  it('activates a free ID and credits the package BV up the tree', async () => {
    await asAdmin();
    const { member } = await adminService.createMember(
      {
        name: 'Topup Tester',
        email: 'topup.tester@example.com',
        mobile: '9811122233',
        sponsorId: DEMO_MEMBER_ID,
        position: 'right',
      },
      { password: 'Start@1234' },
    );
    const sponsorBefore = db.members.get(DEMO_MEMBER_ID).rightBv;

    const activation = await adminService.activateMember(member.id, 'family', 'Cash');
    expect(activation).toMatchObject({ memberId: member.id, bv: 1000, deliveryStatus: 'pending' });
    expect(db.members.get(member.id)).toMatchObject({ status: 'active', selfBv: 1000 });
    expect(db.members.get(DEMO_MEMBER_ID).rightBv).toBe(sponsorBefore + 1000);
    await expect(adminService.activateMember(member.id, 'family')).rejects.toMatchObject({ status: 409 });

    const delivered = await adminService.updateDelivery(activation.id, 'delivered');
    expect(delivered.deliveredAt).toBeTruthy();
  });

  it('validates company masters and keeps names unique within a parent', async () => {
    await asAdmin();
    const state = await adminService.saveMaster('states', { name: 'Goa', countryId: 'IN' });
    await expect(adminService.saveMaster('states', { name: 'goa', countryId: 'IN' })).rejects.toMatchObject({
      status: 422,
    });
    await expect(
      adminService.saveMaster('cities', { name: 'Panaji', stateId: 'nope' }),
    ).rejects.toMatchObject({
      status: 422,
    });
    await expect(
      adminService.saveMaster('cities', { name: 'Panaji', stateId: state.id }),
    ).resolves.toBeTruthy();
    await expect(
      adminService.saveMaster('banks', { bankName: 'X', accountName: 'Y', accountNumber: '12', ifsc: 'BAD' }),
    ).rejects.toMatchObject({ status: 422 });
  });

  it('shows only active company banks to members', async () => {
    await asAdmin();
    const banks = await supportService.getCompanyBanks();
    expect(banks.every((b) => b.active)).toBe(true);
    const inactive = db.masters.banks.find((b) => !b.active);
    expect(banks.some((b) => b.id === inactive.id)).toBe(false);
  });

  it('saves contact form enquiries for the admin', async () => {
    await supportService.sendEnquiry({
      name: 'Visitor',
      email: 'Visitor@Example.com',
      mobile: '',
      subject: '',
      message: 'Please call me about joining.',
    });
    await asAdmin();
    const [latest] = await adminService.getEnquiries();
    expect(latest).toMatchObject({
      email: 'visitor@example.com',
      subject: 'General enquiry',
      status: 'open',
    });
    await expect(adminService.replyEnquiry(latest.id, 'Called back')).resolves.toMatchObject({
      status: 'resolved',
    });
  });

  it('delivers a pending rank reward once', async () => {
    await asAdmin();
    const reward = (await adminService.getRewards()).find((r) => r.status === 'pending');
    await expect(adminService.deliverReward(reward.id, 'Courier')).resolves.toMatchObject({
      status: 'delivered',
    });
    await expect(adminService.deliverReward(reward.id)).rejects.toMatchObject({ status: 409 });
  });

  it('keeps members out of the new admin endpoints', async () => {
    await asDemoMember();
    for (const call of [
      () => adminService.getActivations(),
      () => adminService.getTransactions(),
      () => adminService.getMasters(),
      () => adminService.getEnquiries(),
      () => adminService.getTree(DEMO_MEMBER_ID),
    ]) {
      await expect(call()).rejects.toMatchObject({ status: 403 });
    }
  });
});
