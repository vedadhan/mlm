import { can, PERMISSIONS } from '@/config/permissions';
import { INCENTIVE_TYPES, rankByLevel } from '@/mocks/company';
import { DEMO_MEMBER_ID, db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';

const P = PERMISSIONS;

// Fields a member may change on their own profile. Bank details, sponsor and placement are managed by
// the admin (payouts go to the bank account, so members cannot redirect them).
const SELF_EDITABLE = ['name', 'email', 'mobile', 'dob', 'gender', 'address', 'city', 'state', 'pincode'];

export const getMember = (id) => {
  const member = db.members.get(id);
  if (!member) throw new ApiError('Member not found', 404);
  return member;
};

// Only the demo member has wallet history in the mock data; everyone else starts at zero
export const ledgerFor = (id) => (id === DEMO_MEMBER_ID ? db.ledger : []);
export const topupLedgerFor = (id) => (id === DEMO_MEMBER_ID ? db.topupLedger : []);
export const incomesFor = (id) => db.incomes.filter((income) => income.memberId === id);
export const walletBalance = (id) => ledgerFor(id)[0]?.balance ?? 0;
export const topupBalance = (id) => topupLedgerFor(id)[0]?.balance ?? 0;

// Last 4 weeks of new BV per side — used to check monthly rank maintenance
function monthlyBv(id) {
  if (id !== DEMO_MEMBER_ID) return { left: 0, right: 0 };
  const recent = db.matching.slice(0, 4);
  return {
    left: recent.reduce((t, w) => t + w.newLeft, 0),
    right: recent.reduce((t, w) => t + w.newRight, 0),
  };
}

export function rankProgress(member) {
  const current = rankByLevel(member.rankLevel);
  const next = rankByLevel(member.rankLevel + 1);
  const month = monthlyBv(member.id);
  return {
    current,
    next,
    selfBv: member.selfBv,
    selfDp: member.selfDp ?? 0,
    leftBv: member.leftBv,
    rightBv: member.rightBv,
    monthLeftBv: month.left,
    monthRightBv: month.right,
    maintained: current ? month.left >= current.maintBv && month.right >= current.maintBv : false,
  };
}

function monthlySeries(incomes, months = 6) {
  const now = new Date();
  return Array.from({ length: months }, (_, index) => {
    const date = new Date(now.getFullYear(), now.getMonth() - (months - 1 - index), 1);
    const total = incomes
      .filter((i) => {
        const d = new Date(i.date);
        return d.getFullYear() === date.getFullYear() && d.getMonth() === date.getMonth();
      })
      .reduce((t, i) => t + i.net, 0);
    return { label: date.toLocaleString('en-IN', { month: 'short' }), value: total };
  });
}

const memberService = {
  getProfile: (id) =>
    mockRequest(() => {
      authorize(P.PROFILE_VIEW, { memberId: id });
      return getMember(id);
    }),

  updateProfile: (id, changes) =>
    mockRequest(() => {
      authorize(P.PROFILE_EDIT, { memberId: id });
      if (changes.bank) throw new ApiError('Bank details can only be changed by the administrator', 403);
      const member = getMember(id);
      SELF_EDITABLE.forEach((field) => {
        if (changes[field] !== undefined) member[field] = changes[field];
      });
      if (changes.nominee) member.nominee = { ...member.nominee, ...changes.nominee };
      return member;
    }),

  uploadKyc: (id, documentId, fileName) =>
    mockRequest(() => {
      authorize(P.KYC_UPLOAD, { memberId: id });
      const member = getMember(id);
      member.kyc[documentId] = { status: 'pending', fileName, updatedAt: new Date().toISOString() };
      member.kycStatus = 'pending';
      return member.kyc;
    }),

  getDashboard: (id) =>
    mockRequest(() => {
      const principal = authorize(P.PROFILE_VIEW, { memberId: id });
      // Members whose payout view is blocked get the dashboard without any income figures
      const canViewIncome = can(principal, P.INCOME_VIEW);
      const member = getMember(id);
      const team = db
        .subtreeIds(member.id)
        .slice(1)
        .map((mid) => db.members.get(mid));
      const incomes = canViewIncome ? incomesFor(id) : [];
      const isDemo = id === DEMO_MEMBER_ID;
      const lastWeek = isDemo ? db.matching[0] : null;
      const directs = [...db.members.values()].filter((m) => m.sponsorId === id);
      const activation = db.activations.find((a) => a.memberId === id) ?? null;
      return {
        member,
        canViewIncome,
        totalEarnings: incomes.reduce((t, i) => t + i.net, 0),
        unpaidEarnings: incomes.filter((i) => i.status === 'unpaid').reduce((t, i) => t + i.net, 0),
        walletBalance: walletBalance(id),
        topupBalance: topupBalance(id),
        package: activation && { name: activation.packageName, amount: activation.amount, bv: activation.bv },
        team: {
          total: team.length,
          active: team.filter((m) => m.status === 'active').length,
          inactive: team.filter((m) => m.status !== 'active').length,
          left: member.leftCount ?? 0,
          right: member.rightCount ?? 0,
          direct: directs.length,
          directActive: directs.filter((m) => m.status === 'active').length,
        },
        bv: {
          self: member.selfBv,
          left: member.leftBv ?? 0,
          right: member.rightBv ?? 0,
          carryLeft: lastWeek?.carryLeft ?? 0,
          carryRight: lastWeek?.carryRight ?? 0,
          // Lifetime BV paid out by the weekly matching (the demo's "paid pairs")
          matched: isDemo ? db.matching.reduce((t, w) => t + w.matchedBv, 0) : 0,
        },
        rank: rankProgress(member),
        incomeSeries: monthlySeries(incomes),
        incomeByType: INCENTIVE_TYPES.map((type) => ({
          ...type,
          total: incomes.filter((i) => i.type === type.id).reduce((t, i) => t + i.net, 0),
          unpaid: incomes
            .filter((i) => i.type === type.id && i.status === 'unpaid')
            .reduce((t, i) => t + i.net, 0),
        })),
        recentIncomes: incomes.slice(0, 5),
        recentJoinees: [...team].sort((a, b) => new Date(b.joinedAt) - new Date(a.joinedAt)).slice(0, 5),
      };
    }),

  getRankProgress: (id) =>
    mockRequest(() => {
      authorize(P.RANKS_VIEW, { memberId: id });
      return rankProgress(getMember(id));
    }),
};

export default memberService;
