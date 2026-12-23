export const STORAGE_KEYS = Object.freeze({
  AUTH_TOKEN: 'mlm.authToken',
  SESSION: 'mlm.session',
  CART: 'mlm.cart',
  THEME: 'mlm.theme',
  MOCK_DB: 'mlm.mockDb',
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
});

// Build a concrete path from a pattern: toPath(ROUTES.PRODUCT_DETAIL, { productId: 'p1' })
export const toPath = (pattern, params = {}) =>
  pattern.replace(/:(\w+)/g, (_, key) => encodeURIComponent(params[key] ?? ''));

// Dispatched on window when the API returns 401 so auth state can react without coupling to axios
export const AUTH_UNAUTHORIZED_EVENT = 'auth:unauthorized';
