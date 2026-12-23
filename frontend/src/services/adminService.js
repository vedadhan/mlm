import { PERMISSIONS } from '@/config/permissions';
import { RANKS } from '@/mocks/company';
import { db } from '@/mocks/db';
import { issueCredentials } from '@/services/authService';
import { authorize } from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';
import { passwordError } from '@/utils/password';
import { isEmail, isMobile } from '@/utils/validation';

const P = PERMISSIONS;
const byNewest = (key) => (a, b) => new Date(b[key]) - new Date(a[key]);
const sum = (list, key) => list.reduce((t, item) => t + (item[key] ?? 0), 0);

function findOrThrow(list, id, label) {
  const item = list.find((entry) => entry.id === id);
  if (!item) throw new ApiError(`${label} not found`, 404);
  return item;
}

function memberOrThrow(id) {
  const member = db.members.get(id);
  if (!member) throw new ApiError('Member not found', 404);
  return member;
}

// Admin view of a member: login status, never the password itself
function withLogin(member) {
  const login = db.credentials.get(member.id);
  return {
    ...member,
    hasLogin: Boolean(login),
    mustChangePassword: Boolean(login?.mustChangePassword),
    loginIssuedAt: login?.issuedAt ?? null,
  };
}

const PROFILE_FIELDS = [
  'name',
  'email',
  'mobile',
  'dob',
  'gender',
  'address',
  'city',
  'state',
  'pincode',
  'pan',
];

function assertContactAvailable({ email = '', mobile = '' }, exceptId) {
  if (!isEmail(email)) throw new ApiError('Enter a valid email address', 422);
  if (!isMobile(mobile)) throw new ApiError('Enter a valid 10-digit mobile number', 422);
  const normalized = email.trim().toLowerCase();
  const clash = db.allMembers.find(
    (m) => m.id !== exceptId && (m.email === normalized || m.mobile === mobile),
  );
  if (clash) throw new ApiError(`Email or mobile is already used by ${clash.name} (${clash.id})`, 422);
}

// Shared by "Add member" and join-request approval: creates the member and issues their login.
// login: { password?, mustChangePassword } — an empty password is auto-generated.
function createMemberWithLogin(profile, login) {
  const sponsorId = (profile.sponsorId ?? '').trim().toUpperCase();
  if (sponsorId && !db.members.has(sponsorId))
    throw new ApiError(`Sponsor ID ${sponsorId} was not found`, 422);
  if (!['left', 'right'].includes(profile.position)) throw new ApiError('Select a placement side', 422);
  if ((profile.name ?? '').trim().length < 3) throw new ApiError('Enter the full name', 422);
  assertContactAvailable(profile);
  // Check the password before creating anything, so a rejected password leaves no half-made member
  const invalidPassword = login?.password && passwordError(login.password);
  if (invalidPassword) throw new ApiError(invalidPassword, 422);

  const member = db.addMember({
    ...profile,
    name: profile.name.trim(),
    email: profile.email.trim().toLowerCase(),
    sponsorId,
  });
  const credentials = issueCredentials(member.id, login);
  return { member: withLogin(member), credentials };
}

const adminService = {
  getDashboard: () =>
    mockRequest(() => {
      authorize(P.ADMIN_DASHBOARD);
      const members = db.allMembers;
      const { withdrawals, fundRequests, orders, tickets } = db.admin;
      const activeOrders = orders.filter((o) => o.status !== 'cancelled');
      const now = new Date();
      const series = Array.from({ length: 6 }, (_, index) => {
        const date = new Date(now.getFullYear(), now.getMonth() - (5 - index), 1);
        const value = activeOrders
          .filter((o) => {
            const d = new Date(o.date);
            return d.getFullYear() === date.getFullYear() && d.getMonth() === date.getMonth();
          })
          .reduce((t, o) => t + o.totalDp, 0);
        return { label: date.toLocaleString('en-IN', { month: 'short' }), value };
      });
      return {
        members: {
          total: members.length,
          active: members.filter((m) => m.status === 'active').length,
          inactive: members.filter((m) => m.status !== 'active').length,
          today: members.filter((m) => new Date(m.joinedAt).toDateString() === now.toDateString()).length,
        },
        sales: {
          total: sum(activeOrders, 'totalDp'),
          bv: sum(activeOrders, 'totalBv'),
          orders: orders.length,
        },
        payouts: {
          paid: sum(
            withdrawals.filter((w) => w.status === 'approved'),
            'net',
          ),
          pending: sum(
            withdrawals.filter((w) => w.status === 'pending'),
            'amount',
          ),
        },
        pending: {
          joinRequests: db.joinRequests.filter((r) => r.status === 'pending').length,
          kyc: members.filter((m) => m.kycStatus === 'pending').length,
          withdrawals: withdrawals.filter((w) => w.status === 'pending').length,
          fundRequests: fundRequests.filter((f) => f.status === 'pending').length,
          orders: orders.filter((o) => o.status === 'processing').length,
          tickets: tickets.filter((t) => t.status === 'open').length,
        },
        salesSeries: series,
        recentMembers: [...members].sort(byNewest('joinedAt')).slice(0, 6),
        recentOrders: [...orders].sort(byNewest('date')).slice(0, 6),
      };
    }),

  // ---------- members & credentials ----------
  getMembers: () =>
    mockRequest(() => {
      authorize(P.MEMBERS_VIEW);
      return db.allMembers.map(withLogin).sort(byNewest('joinedAt'));
    }),

  getMember: (id) =>
    mockRequest(() => {
      authorize(P.MEMBERS_VIEW);
      return withLogin(memberOrThrow(id));
    }),

  createMember: (profile, login) =>
    mockRequest(() => {
      authorize(P.MEMBERS_CREATE);
      authorize(P.MEMBERS_CREDENTIALS);
      return createMemberWithLogin(profile, login);
    }),

  updateMember: (id, changes) =>
    mockRequest(() => {
      authorize(P.MEMBERS_EDIT);
      const member = memberOrThrow(id);
      assertContactAvailable({ ...member, ...changes }, id);
      PROFILE_FIELDS.forEach((field) => {
        if (changes[field] !== undefined) member[field] = changes[field];
      });
      member.name = member.name.trim();
      member.email = member.email.trim().toLowerCase();
      if (member.pan) member.pan = member.pan.toUpperCase();
      if (changes.bank) member.bank = { ...member.bank, ...changes.bank };
      if (changes.nominee) member.nominee = { ...member.nominee, ...changes.nominee };
      return withLogin(member);
    }),

  // Issues a login for a member without one, or replaces a forgotten password.
  // The new password is returned once, for the admin to hand over.
  resetPassword: (id, login) =>
    mockRequest(() => {
      authorize(P.MEMBERS_CREDENTIALS);
      memberOrThrow(id);
      return issueCredentials(id, login);
    }),

  setRestrictions: (id, restrictions) =>
    mockRequest(() => {
      authorize(P.MEMBERS_ACCESS);
      const member = memberOrThrow(id);
      member.restrictions = {
        login: Boolean(restrictions.login),
        payout: Boolean(restrictions.payout),
        withdrawal: Boolean(restrictions.withdrawal),
      };
      return withLogin(member);
    }),

  // Manual activation / deactivation of an ID
  setMemberStatus: (id, status) =>
    mockRequest(() => {
      authorize(P.MEMBERS_ACCESS);
      if (!['active', 'inactive'].includes(status)) throw new ApiError('Unknown member status', 422);
      const member = memberOrThrow(id);
      member.status = status;
      if (status === 'active' && !member.activatedAt) member.activatedAt = new Date().toISOString();
      return withLogin(member);
    }),

  // ---------- join requests ----------
  getJoinRequests: () =>
    mockRequest(() => {
      authorize(P.JOIN_REQUESTS_REVIEW);
      return [...db.joinRequests].sort(byNewest('requestedAt'));
    }),

  approveJoinRequest: (id, login) =>
    mockRequest(() => {
      authorize(P.JOIN_REQUESTS_REVIEW);
      authorize(P.MEMBERS_CREATE);
      const request = findOrThrow(db.joinRequests, id, 'Join request');
      if (request.status !== 'pending') throw new ApiError('This request has already been reviewed', 409);
      const { name, email, mobile, dob, gender, city, state, pincode, sponsorId, position } = request;
      const profile = { name, email, mobile, dob, gender, city, state, pincode, sponsorId, position };
      const result = createMemberWithLogin(profile, login);
      Object.assign(request, {
        status: 'approved',
        memberId: result.member.id,
        reviewedAt: new Date().toISOString(),
      });
      return { ...result, request };
    }),

  rejectJoinRequest: (id, remark) =>
    mockRequest(() => {
      authorize(P.JOIN_REQUESTS_REVIEW);
      const request = findOrThrow(db.joinRequests, id, 'Join request');
      if (request.status !== 'pending') throw new ApiError('This request has already been reviewed', 409);
      Object.assign(request, { status: 'rejected', remark, reviewedAt: new Date().toISOString() });
      return request;
    }),

  // ---------- KYC ----------
  getKycRequests: () =>
    mockRequest(() => {
      authorize(P.KYC_REVIEW);
      return db.allMembers.filter((m) => m.kycStatus !== 'not_uploaded').sort(byNewest('joinedAt'));
    }),

  reviewKyc: (id, status) =>
    mockRequest(() => {
      authorize(P.KYC_REVIEW);
      const member = memberOrThrow(id);
      member.kycStatus = status;
      Object.values(member.kyc ?? {}).forEach((doc) => {
        if (doc?.status === 'pending') doc.status = status;
      });
      if (member.kyc?.status === 'pending') member.kyc.status = status;
      return member;
    }),

  // ---------- finance ----------
  getWithdrawals: () =>
    mockRequest(() => {
      authorize(P.WITHDRAWALS_REVIEW);
      return [...db.admin.withdrawals].sort(byNewest('requestedAt'));
    }),

  reviewWithdrawal: (id, status, remark = null) =>
    mockRequest(() => {
      authorize(P.WITHDRAWALS_REVIEW);
      const request = findOrThrow(db.admin.withdrawals, id, 'Withdrawal');
      Object.assign(request, {
        status,
        remark,
        processedAt: new Date().toISOString(),
        utr: status === 'approved' ? `UTR${Date.now().toString().slice(-8)}` : null,
      });
      db.rebuildLedger();
      return request;
    }),

  getFundRequests: () =>
    mockRequest(() => {
      authorize(P.FUND_REQUESTS_REVIEW);
      return [...db.admin.fundRequests].sort(byNewest('requestedAt'));
    }),

  reviewFundRequest: (id, status) =>
    mockRequest(() => {
      authorize(P.FUND_REQUESTS_REVIEW);
      const request = findOrThrow(db.admin.fundRequests, id, 'Fund request');
      request.status = status;
      db.rebuildLedger();
      return request;
    }),

  // ---------- orders & products ----------
  getOrders: () =>
    mockRequest(() => {
      authorize(P.ORDERS_MANAGE);
      return [...db.admin.orders].sort(byNewest('date'));
    }),

  updateOrderStatus: (id, status) =>
    mockRequest(() => {
      authorize(P.ORDERS_MANAGE);
      const order = findOrThrow(db.admin.orders, id, 'Order');
      order.status = status;
      db.rebuildLedger();
      return order;
    }),

  getProducts: () =>
    mockRequest(() => {
      authorize(P.PRODUCTS_MANAGE);
      return db.products;
    }),

  saveProduct: (product) =>
    mockRequest(() => {
      authorize(P.PRODUCTS_MANAGE);
      const values = {
        ...product,
        mrp: Number(product.mrp),
        dp: Number(product.dp),
        bv: Number(product.bv),
        stock: Number(product.stock),
      };
      if (values.dp > values.mrp) throw new ApiError('DP cannot be higher than MRP', 422);
      if (values.id) {
        Object.assign(findOrThrow(db.products, values.id, 'Product'), values);
        return values;
      }
      const created = {
        ...values,
        id: `p${700 + db.products.length}`,
        rating: 0,
        isActive: true,
        bestSeller: false,
      };
      db.products.push(created);
      return created;
    }),

  toggleProduct: (id) =>
    mockRequest(() => {
      authorize(P.PRODUCTS_MANAGE);
      const item = findOrThrow(db.products, id, 'Product');
      item.isActive = !item.isActive;
      return item;
    }),

  // ---------- payouts & ranks ----------
  getPayouts: () =>
    mockRequest(() => {
      authorize(P.PAYOUTS_MANAGE);
      const incomes = [...db.incomes].map((i) => ({
        ...i,
        memberName: db.members.get(i.memberId)?.name ?? '—',
      }));
      return {
        incomes: incomes.sort(byNewest('date')),
        totals: {
          gross: sum(incomes, 'gross'),
          tds: sum(incomes, 'tds'),
          adminCharge: sum(incomes, 'adminCharge'),
          net: sum(incomes, 'net'),
          unpaid: sum(
            incomes.filter((i) => i.status === 'unpaid'),
            'net',
          ),
        },
      };
    }),

  releasePayouts: () =>
    mockRequest(() => {
      authorize(P.PAYOUTS_MANAGE);
      const unpaid = db.incomes.filter((i) => i.status === 'unpaid');
      unpaid.forEach((i) => {
        i.status = 'paid';
      });
      db.rebuildLedger();
      return { released: unpaid.length };
    }),

  getRankAchievers: () =>
    mockRequest(() => {
      authorize(P.RANKS_MANAGE);
      return RANKS.map((rank) => ({
        ...rank,
        achievers: db.allMembers.filter((m) => m.rankLevel === rank.level),
      }));
    }),

  // ---------- support ----------
  getTickets: () =>
    mockRequest(() => {
      authorize(P.SUPPORT_MANAGE);
      return [...db.admin.tickets].sort(byNewest('createdAt'));
    }),

  replyTicket: (id, reply) =>
    mockRequest(() => {
      authorize(P.SUPPORT_MANAGE);
      const ticket = findOrThrow(db.admin.tickets, id, 'Ticket');
      Object.assign(ticket, { reply, status: 'resolved' });
      return ticket;
    }),
};

export default adminService;
