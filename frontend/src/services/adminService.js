import { PERMISSIONS } from '@/config/permissions';
import { INCENTIVE_TYPES, packageById, RANKS } from '@/mocks/company';
import { DEMO_MEMBER_ID, db } from '@/mocks/db';
import { issueCredentials } from '@/services/authService';
import { authorize } from '@/services/authz';
import { walletBalance } from '@/services/memberService';
import { ApiError, mockRequest } from '@/services/mock';
import { buildTree, levelWise } from '@/services/teamService';
import { passwordError } from '@/utils/password';
import { isEmail, isMobile } from '@/utils/validation';

const P = PERMISSIONS;
const byNewest = (key) => (a, b) => new Date(b[key]) - new Date(a[key]);
const WEEK = 7 * 24 * 60 * 60 * 1000;
export const DELIVERY_STATUSES = ['pending', 'dispatched', 'delivered'];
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
      const isToday = (value) => Boolean(value) && new Date(value).toDateString() === now.toDateString();
      const isBlocked = (m) => Boolean(m.restrictions?.login);

      // Company turnover = product sales (DP) + ID activations
      const turnover = [
        ...activeOrders.map((o) => ({ date: o.date, amount: o.totalDp })),
        ...db.activations.map((a) => ({ date: a.activatedAt, amount: a.amount })),
      ];
      const paidOut = withdrawals.filter((w) => w.status === 'approved');
      const sumToday = (list, key, dateKey) =>
        sum(
          list.filter((x) => isToday(x[dateKey])),
          key,
        );

      const inRange = (value, from, to) => {
        const d = new Date(value);
        return d >= from && d < to;
      };
      const monthStart = (offset) => new Date(now.getFullYear(), now.getMonth() - offset, 1);
      const months = Array.from({ length: 6 }, (_, i) => {
        const from = monthStart(5 - i);
        return { from, to: monthStart(4 - i), label: from.toLocaleString('en-IN', { month: 'short' }) };
      });
      const thisWeek = new Date(now);
      thisWeek.setHours(0, 0, 0, 0);
      thisWeek.setDate(thisWeek.getDate() - thisWeek.getDay());
      const weeks = Array.from({ length: 8 }, (_, i) => {
        const from = new Date(thisWeek.getTime() - (7 - i) * WEEK);
        return {
          from,
          to: new Date(from.getTime() + WEEK),
          label: from.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' }),
        };
      });
      const series = (ranges, list, dateKey, value) =>
        ranges.map(({ from, to, label }) => ({
          label,
          value: list.filter((x) => inRange(x[dateKey], from, to)).reduce((t, x) => t + value(x), 0),
        }));

      // Members by state: the four largest, the rest folded into "Other"
      const byState = new Map();
      members.forEach((m) => {
        const state = m.state || 'Unknown';
        byState.set(state, (byState.get(state) ?? 0) + 1);
      });
      const states = [...byState.entries()].sort((a, b) => b[1] - a[1]);
      const regions = [
        ...states.slice(0, 4).map(([label, value]) => ({ label, value })),
        { label: 'Other', value: states.slice(4).reduce((t, [, v]) => t + v, 0) },
      ].filter((r) => r.value > 0);

      // Year-wise figures for the "Latest update" card
      const year = now.getFullYear();
      const yearly = Object.fromEntries(
        [year, year - 1, year - 2].map((y) => {
          const inYear = (value) => Boolean(value) && new Date(value).getFullYear() === y;
          const yearOrders = activeOrders.filter((o) => inYear(o.date));
          const yearActivations = db.activations.filter((a) => inYear(a.activatedAt));
          return [
            y,
            {
              joinings: members.filter((m) => inYear(m.joinedAt)).length,
              activations: yearActivations.length,
              activationAmount: sum(yearActivations, 'amount'),
              orders: yearOrders.length,
              sales: sum(yearOrders, 'totalDp'),
              bv: sum(yearOrders, 'totalBv'),
              payouts: sum(
                paidOut.filter((w) => inYear(w.processedAt)),
                'net',
              ),
              incomes: sum(
                db.incomes.filter((i) => inYear(i.date)),
                'net',
              ),
              rewards: db.rewards.filter((r) => inYear(r.achievedAt)).length,
            },
          ];
        }),
      );

      const ordersByMonth = series(months, activeOrders, 'date', () => 1);
      const pendingWithdrawals = withdrawals.filter((w) => w.status === 'pending');
      // Wallet money members have not asked to withdraw yet
      const walletTotal =
        walletBalance(DEMO_MEMBER_ID) +
        members.filter((m) => m.id !== DEMO_MEMBER_ID).reduce((t, m) => t + (m.wallet ?? 0), 0);

      return {
        cards: {
          income: { total: sum(turnover, 'amount'), today: sumToday(turnover, 'amount', 'date') },
          spend: { total: sum(paidOut, 'net'), today: sumToday(paidOut, 'net', 'processedAt') },
          withdrawalToday: sumToday(paidOut, 'net', 'processedAt'),
          registrationsToday: members.filter((m) => isToday(m.joinedAt)).length,
          paidToday: members.filter((m) => isToday(m.activatedAt)).length,
          freeToday: members.filter((m) => isToday(m.joinedAt) && m.status !== 'active').length,
          totalMembers: members.length,
          activeMembers: members.filter((m) => m.status === 'active' && !isBlocked(m)).length,
          inactiveMembers: members.filter((m) => m.status !== 'active' && !isBlocked(m)).length,
          blockedMembers: members.filter(isBlocked).length,
          requestedWithdrawal: sum(
            withdrawals.filter((w) => w.status !== 'rejected'),
            'amount',
          ),
          paidWithdrawal: sum(paidOut, 'amount'),
          unpaidWithdrawal: sum(pendingWithdrawals, 'amount'),
          unrequestedWithdrawal: walletTotal,
        },
        turnover: {
          month: series(months, turnover, 'date', (x) => x.amount),
          week: series(weeks, turnover, 'date', (x) => x.amount),
        },
        orders: {
          series: ordersByMonth,
          current: ordersByMonth.at(-1).value,
          previous: ordersByMonth.at(-2).value,
        },
        regions,
        yearly,
        pending: {
          joinRequests: db.joinRequests.filter((r) => r.status === 'pending').length,
          kyc: members.filter((m) => m.kycStatus === 'pending').length,
          withdrawals: pendingWithdrawals.length,
          fundRequests: fundRequests.filter((f) => f.status === 'pending').length,
          orders: orders.filter((o) => o.status === 'processing').length,
          deliveries: db.activations.filter((a) => a.deliveryStatus !== 'delivered').length,
          rewards: db.rewards.filter((r) => r.status === 'pending').length,
          tickets: tickets.filter((t) => t.status === 'open').length,
          enquiries: db.enquiries.filter((e) => e.status === 'open').length,
        },
        recentMembers: [...members].sort(byNewest('joinedAt')).slice(0, 6),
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
  // ---------- activation (ID top-up) & kit delivery ----------
  getActivations: () =>
    mockRequest(() => {
      authorize(P.ACTIVATIONS_MANAGE);
      return [...db.activations].sort(byNewest('activatedAt'));
    }),

  // Activates an inactive ID with a package and credits its BV to the member and every upline leg
  activateMember: (memberId, packageId, mode = 'Admin') =>
    mockRequest(() => {
      authorize(P.ACTIVATIONS_MANAGE);
      const member = memberOrThrow(memberId.trim().toUpperCase());
      const pkg = packageById(packageId);
      if (!pkg) throw new ApiError('Select a package', 422);
      if (member.status === 'active') throw new ApiError(`${member.id} is already active`, 409);
      const now = new Date().toISOString();
      Object.assign(member, { status: 'active', activatedAt: now, selfBv: (member.selfBv ?? 0) + pkg.bv });
      let child = member;
      let upline = db.members.get(member.parentId);
      while (upline) {
        const key = upline.leftId === child.id ? 'leftBv' : 'rightBv';
        upline[key] = (upline[key] ?? 0) + pkg.bv;
        child = upline;
        upline = db.members.get(upline.parentId);
      }
      const activation = {
        id: `ACT${9001 + db.activations.length}`,
        memberId: member.id,
        memberName: member.name,
        packageId: pkg.id,
        packageName: pkg.name,
        amount: pkg.amount,
        bv: pkg.bv,
        mode,
        activatedAt: now,
        deliveryStatus: 'pending',
        deliveredAt: null,
      };
      db.activations.unshift(activation);
      return activation;
    }),

  updateDelivery: (id, status) =>
    mockRequest(() => {
      authorize(P.ACTIVATIONS_MANAGE);
      if (!DELIVERY_STATUSES.includes(status)) throw new ApiError('Unknown delivery status', 422);
      const activation = findOrThrow(db.activations, id, 'Activation');
      Object.assign(activation, {
        deliveryStatus: status,
        deliveredAt: status === 'delivered' ? new Date().toISOString() : null,
      });
      return activation;
    }),

  // ---------- rank rewards ----------
  getRewards: () =>
    mockRequest(() => {
      authorize(P.REWARDS_MANAGE);
      return [...db.rewards].sort(byNewest('achievedAt'));
    }),

  deliverReward: (id, remark = '') =>
    mockRequest(() => {
      authorize(P.REWARDS_MANAGE);
      const reward = findOrThrow(db.rewards, id, 'Reward');
      if (reward.status === 'delivered') throw new ApiError('This reward is already delivered', 409);
      Object.assign(reward, {
        status: 'delivered',
        deliveredAt: new Date().toISOString(),
        remark: remark.trim() || null,
      });
      return reward;
    }),

  // ---------- company masters: banks, countries, states, cities ----------
  getMasters: () =>
    mockRequest(() => {
      authorize(P.MASTERS_MANAGE);
      return db.masters;
    }),

  saveMaster: (kind, values) =>
    mockRequest(() => {
      authorize(P.MASTERS_MANAGE);
      const list = db.masters[kind];
      if (!list) throw new ApiError('Unknown master', 404);
      const clean = Object.fromEntries(
        Object.entries(values).map(([key, value]) => [key, typeof value === 'string' ? value.trim() : value]),
      );
      if (kind === 'banks') {
        if (!clean.bankName) throw new ApiError('Bank name is required', 422);
        if (!clean.accountName) throw new ApiError('Account holder name is required', 422);
        if (!/^\d{9,18}$/.test(clean.accountNumber ?? ''))
          throw new ApiError('Enter a valid account number', 422);
        clean.ifsc = (clean.ifsc ?? '').toUpperCase();
        if (!/^[A-Z]{4}0[A-Z0-9]{6}$/.test(clean.ifsc)) throw new ApiError('Enter a valid IFSC code', 422);
      } else {
        if (!clean.name) throw new ApiError('Name is required', 422);
        if (kind === 'states' && !db.masters.countries.some((c) => c.id === clean.countryId))
          throw new ApiError('Select a country', 422);
        if (kind === 'cities' && !db.masters.states.some((st) => st.id === clean.stateId))
          throw new ApiError('Select a state', 422);
        // Names are unique within their parent (a city per state, a state per country)
        const parentKey = { states: 'countryId', cities: 'stateId' }[kind];
        const clash = list.find(
          (item) =>
            item.id !== clean.id &&
            item.name.toLowerCase() === clean.name.toLowerCase() &&
            (!parentKey || item[parentKey] === clean[parentKey]),
        );
        if (clash) throw new ApiError(`${clash.name} already exists`, 422);
      }
      if (clean.id) return Object.assign(findOrThrow(list, clean.id, 'Record'), clean);
      const prefix = { banks: 'BNK', countries: 'CN', states: 'ST', cities: 'CT' }[kind];
      const created = { ...clean, id: `${prefix}${Date.now().toString().slice(-6)}`, active: true };
      list.push(created);
      return created;
    }),

  toggleMaster: (kind, id) =>
    mockRequest(() => {
      authorize(P.MASTERS_MANAGE);
      const item = findOrThrow(db.masters[kind] ?? [], id, 'Record');
      item.active = !item.active;
      return item;
    }),

  // ---------- income, payment & transaction reports ----------
  getIncomes: () =>
    mockRequest(() => {
      authorize(P.PAYOUTS_MANAGE);
      return db.incomes
        .map((i) => ({ ...i, memberName: db.members.get(i.memberId)?.name ?? '—' }))
        .sort(byNewest('date'));
    }),

  // Every wallet movement across the company, newest first
  getTransactions: () =>
    mockRequest(() => {
      authorize(P.TRANSACTIONS_VIEW);
      const name = (id) => db.members.get(id)?.name ?? '—';
      const typeName = (id) => INCENTIVE_TYPES.find((t) => t.id === id)?.name ?? id;
      const rows = [
        ...db.incomes
          .filter((i) => i.status === 'paid' && i.net > 0)
          .map((i) => ({
            ref: i.id,
            date: i.date,
            memberId: i.memberId,
            category: 'Income',
            description: typeName(i.type),
            type: 'credit',
            amount: i.net,
          })),
        ...db.admin.fundRequests
          .filter((f) => f.status === 'approved')
          .map((f) => ({
            ref: f.id,
            date: f.requestedAt,
            memberId: f.memberId,
            category: 'Fund added',
            description: `${f.mode} · ${f.utr}`,
            type: 'credit',
            amount: f.amount,
          })),
        ...db.admin.withdrawals
          .filter((w) => w.status !== 'rejected')
          .map((w) => ({
            ref: w.id,
            date: w.requestedAt,
            memberId: w.memberId,
            category: 'Withdrawal',
            description: w.status === 'approved' ? `Paid · ${w.utr}` : 'Awaiting approval',
            type: 'debit',
            amount: w.amount,
          })),
        ...db.transfers.flatMap((t) => [
          {
            ref: `${t.id}-D`,
            date: t.date,
            memberId: t.fromId,
            category: 'Transfer',
            description: `To ${t.toName} (${t.toId})`,
            type: 'debit',
            amount: t.amount,
          },
          {
            ref: `${t.id}-C`,
            date: t.date,
            memberId: t.toId,
            category: 'Transfer',
            description: `From ${name(t.fromId)} (${t.fromId})`,
            type: 'credit',
            amount: t.amount,
          },
        ]),
        ...db.admin.orders
          .filter((o) => o.paymentMode === 'Wallet' && o.status !== 'cancelled')
          .map((o) => ({
            ref: o.id,
            date: o.date,
            memberId: o.memberId,
            category: 'Purchase',
            description: `${o.items.length} item(s)`,
            type: 'debit',
            amount: o.totalDp,
          })),
        ...db.activations
          .filter((a) => a.mode === 'Wallet')
          .map((a) => ({
            ref: a.id,
            date: a.activatedAt,
            memberId: a.memberId,
            category: 'Activation',
            description: a.packageName,
            type: 'debit',
            amount: a.amount,
          })),
      ];
      return rows
        .map((row) => ({ ...row, id: row.ref, memberName: name(row.memberId) }))
        .sort(byNewest('date'));
    }),

  // What goes out at the next payout: unpaid incomes to credit + pending withdrawals to pay, per member
  getUpcomingPayments: () =>
    mockRequest(() => {
      authorize(P.PAYOUTS_MANAGE);
      const rows = new Map();
      const entry = (id) => {
        if (!rows.has(id)) {
          const m = db.members.get(id);
          rows.set(id, {
            id,
            memberName: m?.name ?? '—',
            mobile: m?.mobile ?? '',
            bank: m?.bank?.accountNumber ? `${m.bank.bankName} · ${m.bank.accountNumber}` : null,
            unpaidIncome: 0,
            incomeCount: 0,
            pendingWithdrawal: 0,
            onHold: Boolean(m?.restrictions?.payout || m?.restrictions?.withdrawal),
          });
        }
        return rows.get(id);
      };
      db.incomes
        .filter((i) => i.status === 'unpaid')
        .forEach((i) => {
          const row = entry(i.memberId);
          row.unpaidIncome += i.net;
          row.incomeCount += 1;
        });
      db.admin.withdrawals
        .filter((w) => w.status === 'pending')
        .forEach((w) => {
          entry(w.memberId).pendingWithdrawal += w.amount;
        });
      return [...rows.values()]
        .map((r) => ({ ...r, total: r.unpaidIncome + r.pendingWithdrawal }))
        .sort((a, b) => b.total - a.total);
    }),

  // ---------- genealogy (any member's tree) ----------
  getTree: (rootId, depth = 3) =>
    mockRequest(() => {
      authorize(P.GENEALOGY_VIEW);
      return buildTree(memberOrThrow(rootId.trim().toUpperCase()).id, depth);
    }),

  getLevelWise: (memberId) =>
    mockRequest(() => {
      authorize(P.GENEALOGY_VIEW);
      const member = memberOrThrow(memberId.trim().toUpperCase());
      return { member: { id: member.id, name: member.name }, levels: levelWise(member.id) };
    }),

  // IDs at the top of a binary tree (placed directly under the company), largest team first
  getTreeRoots: () =>
    mockRequest(() => {
      authorize(P.GENEALOGY_VIEW);
      return db.allMembers
        .filter((m) => !db.members.has(m.parentId))
        .map((m) => ({ id: m.id, name: m.name, size: 1 + (m.leftCount ?? 0) + (m.rightCount ?? 0) }))
        .sort((a, b) => b.size - a.size);
    }),

  // ---------- website enquiries ----------
  getEnquiries: () =>
    mockRequest(() => {
      authorize(P.ENQUIRIES_MANAGE);
      return [...db.enquiries].sort(byNewest('createdAt'));
    }),

  replyEnquiry: (id, reply) =>
    mockRequest(() => {
      authorize(P.ENQUIRIES_MANAGE);
      const enquiry = findOrThrow(db.enquiries, id, 'Enquiry');
      Object.assign(enquiry, { reply: reply.trim() || null, status: 'resolved' });
      return enquiry;
    }),
};

export default adminService;
