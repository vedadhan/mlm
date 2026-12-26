export const STORAGE_KEYS = Object.freeze({
  AUTH_TOKEN: 'ayuvexa.authToken',
  SESSION: 'ayuvexa.session',
  CART: 'ayuvexa.cart',
  THEME: 'ayuvexa.theme',
  UI: 'ayuvexa.ui',
});

export const ROLES = Object.freeze({
  MEMBER: 'member',
  ADMIN: 'admin',
});

export const ROUTES = Object.freeze({
  // Public site
  HOME: '/',
  ABOUT: '/about',
  MISSION: '/mission',
  VISION: '/vision',
  PRODUCTS: '/products',
  PRODUCT_DETAIL: '/products/:productId',
  BUSINESS_PLAN: '/business-plan',
  FAQ: '/faq',
  CONTACT: '/contact',
  LOGIN: '/login',
  REGISTER: '/register',
  FORGOT_PASSWORD: '/forgot-password',

  // Member panel
  MEMBER: '/member',
  MEMBER_DASHBOARD: '/member/dashboard',
  MEMBER_PROFILE: '/member/profile',
  MEMBER_EDIT_PROFILE: '/member/profile/edit',
  MEMBER_KYC: '/member/kyc',
  MEMBER_CHANGE_PASSWORD: '/member/change-password',
  MEMBER_WELCOME_LETTER: '/member/welcome-letter',
  MEMBER_ID_CARD: '/member/id-card',
  MEMBER_GENEALOGY: '/member/team/genealogy',
  MEMBER_DIRECT_TEAM: '/member/team/direct',
  MEMBER_LEFT_TEAM: '/member/team/left',
  MEMBER_RIGHT_TEAM: '/member/team/right',
  MEMBER_ALL_DOWNLINE: '/member/team/all',
  MEMBER_LEVEL_DOWNLINE: '/member/team/levels',
  MEMBER_REFERRAL: '/member/team/referral',
  MEMBER_INCOME_REPORT: '/member/income',
  MEMBER_INCOME_TYPE: '/member/income/:incomeType',
  MEMBER_MATCHING: '/member/income/matching-bonus',
  MEMBER_RANKS: '/member/ranks',
  MEMBER_ACTIVATE: '/member/activation/activate',
  MEMBER_TOPUP_WALLET: '/member/activation/wallet',
  MEMBER_INCOME_TO_TOPUP: '/member/activation/from-income',
  MEMBER_WALLET: '/member/wallet',
  MEMBER_FUND_REQUEST: '/member/wallet/fund-request',
  MEMBER_FUND_TRANSFER: '/member/wallet/transfer',
  MEMBER_WITHDRAW: '/member/wallet/withdraw',
  MEMBER_SHOP: '/member/shop',
  MEMBER_CART: '/member/shop/cart',
  MEMBER_ORDERS: '/member/orders',
  MEMBER_SUPPORT: '/member/support',

  // Admin panel
  ADMIN_LOGIN: '/admin/login',
  ADMIN: '/admin',
  ADMIN_DASHBOARD: '/admin/dashboard',
  ADMIN_MEMBERS: '/admin/members',
  ADMIN_MEMBER_CREATE: '/admin/members/new',
  ADMIN_MEMBER_MANAGE: '/admin/members/:memberId',
  ADMIN_JOIN_REQUESTS: '/admin/join-requests',
  ADMIN_KYC: '/admin/kyc',
  ADMIN_WITHDRAWALS: '/admin/withdrawals',
  ADMIN_FUND_REQUESTS: '/admin/fund-requests',
  ADMIN_ORDERS: '/admin/orders',
  ADMIN_PRODUCTS: '/admin/products',
  ADMIN_PAYOUTS: '/admin/payouts',
  ADMIN_RANKS: '/admin/ranks',
  ADMIN_SUPPORT: '/admin/support',
  ADMIN_SUGGESTIONS: '/admin/support/suggestions',
  ADMIN_ENQUIRIES: '/admin/enquiries',
  ADMIN_REWARD_DELIVERY: '/admin/ranks/deliver',
  ADMIN_ACTIVATE: '/admin/activation/topup',
  ADMIN_ACTIVATION_REPORT: '/admin/activation/report',
  ADMIN_PACKAGE_DELIVERY: '/admin/activation/delivery',
  ADMIN_FUND_REJECTED: '/admin/fund-requests/rejected',
  ADMIN_MASTER: '/admin/company/:master',
  ADMIN_INCOME: '/admin/income',
  ADMIN_INCOME_TYPE: '/admin/income/:incomeType',
  ADMIN_RUNNING_INCOME: '/admin/payments/running-income',
  ADMIN_PAID_PAYMENTS: '/admin/payments/paid',
  ADMIN_TRANSACTIONS: '/admin/payments/transactions',
  ADMIN_UPCOMING_PAYMENTS: '/admin/payments/upcoming',
  ADMIN_MEMBER_EDIT: '/admin/members/edit',
  ADMIN_MEMBER_ACCESS: '/admin/members/access',
  ADMIN_GENEALOGY: '/admin/genealogy',
  ADMIN_LEVEL_DOWNLINE: '/admin/level-downline',
  ADMIN_KYC_VERIFIED: '/admin/kyc/verified',
  ADMIN_KYC_REJECTED: '/admin/kyc/rejected',
});

// Build a concrete path from a pattern: toPath(ROUTES.PRODUCT_DETAIL, { productId: 'p1' })
export const toPath = (pattern, params = {}) =>
  pattern.replace(/:(\w+)/g, (_, key) => encodeURIComponent(params[key] ?? ''));

// Dispatched on window when the API returns 401 so auth state can react without coupling to axios
export const AUTH_UNAUTHORIZED_EVENT = 'auth:unauthorized';
