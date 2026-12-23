import { ROLES } from '@/config/constants';
import { can, NO_RESTRICTIONS, PERMISSIONS as P } from '@/config/permissions';

const member = (restrictions = NO_RESTRICTIONS) => ({ role: ROLES.MEMBER, restrictions });
const admin = { role: ROLES.ADMIN };

describe('can', () => {
  it('grants each role only its own permissions', () => {
    expect(can(member(), P.WALLET_WITHDRAW)).toBe(true);
    expect(can(member(), P.MEMBERS_CREATE)).toBe(false);
    expect(can(admin, P.MEMBERS_CREATE)).toBe(true);
    expect(can(admin, P.WALLET_WITHDRAW)).toBe(false);
  });

  it('denies everything without a session', () => {
    expect(can(null, P.PROFILE_VIEW)).toBe(false);
    expect(can({}, P.PROFILE_VIEW)).toBe(false);
  });

  it('revokes permissions for restricted members', () => {
    const noPayout = member({ ...NO_RESTRICTIONS, payout: true });
    expect(can(noPayout, P.INCOME_VIEW)).toBe(false);
    expect(can(noPayout, P.WALLET_WITHDRAW)).toBe(true);

    const noWithdrawal = member({ ...NO_RESTRICTIONS, withdrawal: true });
    expect(can(noWithdrawal, P.WALLET_WITHDRAW)).toBe(false);
    expect(can(noWithdrawal, P.WALLET_TRANSFER)).toBe(false);
    expect(can(noWithdrawal, P.INCOME_VIEW)).toBe(true);

    const blocked = member({ ...NO_RESTRICTIONS, login: true });
    expect(can(blocked, P.PROFILE_VIEW)).toBe(false);
  });
});
