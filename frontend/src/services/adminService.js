import { get, patch, path, post, postOnce, put } from '@/services/api/request';

const adminService = {
  getDashboard: () => get('/admin/dashboard'),

  // ---------- members & credentials ----------
  getMembers: () => get('/admin/members'),
  getMember: (id) => get(path`/admin/members/${id}`),
  // login: { password?, mustChangePassword } — an empty password is generated and returned once
  createMember: (profile, login) => post('/admin/members', { profile, login }),
  updateMember: (id, changes) => patch(path`/admin/members/${id}`, changes),
  resetPassword: (id, login) => post(path`/admin/members/${id}/password`, login),
  setRestrictions: (id, restrictions) => put(path`/admin/members/${id}/restrictions`, restrictions),
  setMemberStatus: (id, status) => put(path`/admin/members/${id}/status`, { status }),

  // ---------- join requests ----------
  getJoinRequests: () => get('/admin/join-requests'),
  approveJoinRequest: (id, login) => post(path`/admin/join-requests/${id}/approve`, login),
  rejectJoinRequest: (id, remark) => post(path`/admin/join-requests/${id}/reject`, { remark }),

  // ---------- KYC ----------
  getKycRequests: () => get('/admin/kyc'),
  // Decides about one document. Returns the member, with the new state of all documents.
  reviewKyc: (id, { documentId, status, remark = null }) =>
    put(path`/admin/kyc/${id}`, { documentId, status, remark }),

  // ---------- finance ----------
  getWithdrawals: () => get('/admin/withdrawals'),
  reviewWithdrawal: (id, { status, remark = null, utr = null }) =>
    put(path`/admin/withdrawals/${id}/review`, { status, remark, utr }),
  getFundRequests: () => get('/admin/fund-requests'),
  reviewFundRequest: (id, status, remark = null) =>
    put(path`/admin/fund-requests/${id}/review`, { status, remark }),

  // ---------- orders & products ----------
  getOrders: () => get('/admin/orders'),
  updateOrderStatus: (id, status) => put(path`/admin/orders/${id}/status`, { status }),
  getProducts: () => get('/admin/products'),
  saveProduct: (product) =>
    product.id ? put(path`/admin/products/${product.id}`, product) : post('/admin/products', product),
  toggleProduct: (id) => post(path`/admin/products/${id}/toggle`),

  // ---------- joining packages ----------
  getPackages: () => get('/admin/packages'),
  savePackage: ({ id, ...values }) =>
    id ? put(path`/admin/packages/${id}`, values) : post('/admin/packages', values),

  // ---------- payouts & ranks ----------
  getPayouts: () => get('/admin/payouts'),
  releasePayouts: () => postOnce('/admin/payouts/release'),
  getRankAchievers: () => get('/admin/ranks'),

  // ---------- support ----------
  getTickets: () => get('/admin/tickets'),
  replyTicket: (id, reply) => post(path`/admin/tickets/${id}/reply`, { reply }),

  // ---------- activation (ID top-up) & kit delivery ----------
  getActivations: () => get('/admin/activations'),
  activateMember: (memberId, packageId, mode = 'Admin') =>
    post('/admin/activations', { memberId, packageId, mode }),
  updateDelivery: (id, status) => put(path`/admin/activations/${id}/delivery`, { status }),

  // ---------- rank rewards ----------
  getRewards: () => get('/admin/rewards'),
  deliverReward: (id, remark = '') => post(path`/admin/rewards/${id}/deliver`, { remark }),

  // ---------- company masters: banks, countries, states, cities ----------
  getMasters: () => get('/admin/masters'),
  saveMaster: (kind, values) =>
    values.id
      ? put(path`/admin/masters/${kind}/${values.id}`, values)
      : post(path`/admin/masters/${kind}`, values),
  toggleMaster: (kind, id) => post(path`/admin/masters/${kind}/${id}/toggle`),

  // ---------- income, payment & transaction reports ----------
  getIncomes: () => get('/admin/incomes'),
  // Every wallet movement across the company, newest first
  getTransactions: () => get('/admin/transactions'),
  // What goes out at the next payout: unpaid incomes to credit + pending withdrawals to pay, per member
  getUpcomingPayments: () => get('/admin/payouts/upcoming'),

  // ---------- genealogy (any member's tree) ----------
  getTree: (rootId, depth = 3) => get(path`/admin/genealogy/${rootId}`, { depth }),
  getLevelWise: (memberId) => get(path`/admin/genealogy/${memberId}/levels`),
  // IDs at the top of a binary tree (placed directly under the company), largest team first
  getTreeRoots: () => get('/admin/genealogy/roots'),

  // ---------- website enquiries ----------
  getEnquiries: () => get('/admin/enquiries'),
  replyEnquiry: (id, reply) => post(path`/admin/enquiries/${id}/reply`, { reply }),
};

export default adminService;
