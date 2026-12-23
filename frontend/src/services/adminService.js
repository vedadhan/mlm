import { RANKS } from '@/mocks/company';
import { db } from '@/mocks/db';
import { ApiError, mockRequest } from '@/services/mock';

const byNewest = (key) => (a, b) => new Date(b[key]) - new Date(a[key]);
const sum = (list, key) => list.reduce((t, item) => t + (item[key] ?? 0), 0);

function findOrThrow(list, id, label) {
  const item = list.find((entry) => entry.id === id);
  if (!item) throw new ApiError(`${label} not found`, 404);
  return item;
}

const adminService = {
  getDashboard: () =>
    mockRequest(() => {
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

  getMembers: () => mockRequest(() => [...db.allMembers].sort(byNewest('joinedAt'))),

  setMemberStatus: (id, status) =>
    mockRequest(() => {
      const member = findOrThrow(db.allMembers, id, 'Member');
      member.status = status;
      const treeMember = db.members.get(id);
      if (treeMember) treeMember.status = status;
      return member;
    }),

  getKycRequests: () =>
    mockRequest(() => db.allMembers.filter((m) => m.kycStatus !== 'not_uploaded').sort(byNewest('joinedAt'))),

  reviewKyc: (id, status) =>
    mockRequest(() => {
      const member = findOrThrow(db.allMembers, id, 'Member');
      member.kycStatus = status;
      const treeMember = db.members.get(id);
      if (treeMember?.kyc) {
        Object.values(treeMember.kyc).forEach((doc) => {
          if (doc.status === 'pending') doc.status = status;
        });
      }
      return member;
    }),

  getWithdrawals: () => mockRequest(() => [...db.admin.withdrawals].sort(byNewest('requestedAt'))),

  reviewWithdrawal: (id, status, remark = null) =>
    mockRequest(() => {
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

  getFundRequests: () => mockRequest(() => [...db.admin.fundRequests].sort(byNewest('requestedAt'))),

  reviewFundRequest: (id, status) =>
    mockRequest(() => {
      const request = findOrThrow(db.admin.fundRequests, id, 'Fund request');
      request.status = status;
      db.rebuildLedger();
      return request;
    }),

  getOrders: () => mockRequest(() => [...db.admin.orders].sort(byNewest('date'))),

  updateOrderStatus: (id, status) =>
    mockRequest(() => {
      const order = findOrThrow(db.admin.orders, id, 'Order');
      order.status = status;
      db.rebuildLedger();
      return order;
    }),

  getProducts: () => mockRequest(() => db.products),

  saveProduct: (product) =>
    mockRequest(() => {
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
      const item = findOrThrow(db.products, id, 'Product');
      item.isActive = !item.isActive;
      return item;
    }),

  getPayouts: () =>
    mockRequest(() => {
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
      const unpaid = db.incomes.filter((i) => i.status === 'unpaid');
      unpaid.forEach((i) => {
        i.status = 'paid';
      });
      db.rebuildLedger();
      return { released: unpaid.length };
    }),

  getRankAchievers: () =>
    mockRequest(() =>
      RANKS.map((rank) => ({
        ...rank,
        achievers: db.allMembers.filter((m) => m.rankLevel === rank.level),
      })),
    ),

  getTickets: () => mockRequest(() => [...db.admin.tickets].sort(byNewest('createdAt'))),

  replyTicket: (id, reply) =>
    mockRequest(() => {
      const ticket = findOrThrow(db.admin.tickets, id, 'Ticket');
      Object.assign(ticket, { reply, status: 'resolved' });
      return ticket;
    }),
};

export default adminService;
