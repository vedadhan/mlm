import { ROLES } from '@/config/constants';

// Role-based access control. One table shared by the UI (nav, route guards, buttons) and the mock API
// (services/authz.js), so a permission hidden in the UI is also refused by the "server".
export const PERMISSIONS = Object.freeze({
  // Member panel
  PROFILE_VIEW: 'profile:view',
  PROFILE_EDIT: 'profile:edit',
  KYC_UPLOAD: 'kyc:upload',
  PASSWORD_CHANGE: 'password:change',
  TEAM_VIEW: 'team:view',
  TEAM_REFER: 'team:refer',
  INCOME_VIEW: 'income:view',
  RANKS_VIEW: 'ranks:view',
  WALLET_VIEW: 'wallet:view',
  WALLET_FUND_REQUEST: 'wallet:fund-request',
  WALLET_TRANSFER: 'wallet:transfer',
  WALLET_WITHDRAW: 'wallet:withdraw',
  ID_ACTIVATE: 'id:activate',
  SHOP_ORDER: 'shop:order',
  SUPPORT_USE: 'support:use',

  // Admin panel
  ADMIN_DASHBOARD: 'admin:dashboard',
  MEMBERS_VIEW: 'members:view',
  MEMBERS_CREATE: 'members:create',
  MEMBERS_EDIT: 'members:edit',
  MEMBERS_CREDENTIALS: 'members:credentials',
  MEMBERS_ACCESS: 'members:access',
  JOIN_REQUESTS_REVIEW: 'join-requests:review',
  KYC_REVIEW: 'kyc:review',
  WITHDRAWALS_REVIEW: 'withdrawals:review',
  FUND_REQUESTS_REVIEW: 'fund-requests:review',
  ORDERS_MANAGE: 'orders:manage',
  PRODUCTS_MANAGE: 'products:manage',
  PAYOUTS_MANAGE: 'payouts:manage',
  RANKS_MANAGE: 'ranks:manage',
  SUPPORT_MANAGE: 'support:manage',
  GENEALOGY_VIEW: 'genealogy:view',
  ACTIVATIONS_MANAGE: 'activations:manage',
  REWARDS_MANAGE: 'rewards:manage',
  MASTERS_MANAGE: 'masters:manage',
  TRANSACTIONS_VIEW: 'transactions:view',
  ENQUIRIES_MANAGE: 'enquiries:manage',
});

const P = PERMISSIONS;

export const ROLE_PERMISSIONS = Object.freeze({
  [ROLES.MEMBER]: new Set([
    P.PROFILE_VIEW,
    P.PROFILE_EDIT,
    P.KYC_UPLOAD,
    P.PASSWORD_CHANGE,
    P.TEAM_VIEW,
    P.TEAM_REFER,
    P.INCOME_VIEW,
    P.RANKS_VIEW,
    P.WALLET_VIEW,
    P.WALLET_FUND_REQUEST,
    P.WALLET_TRANSFER,
    P.WALLET_WITHDRAW,
    P.ID_ACTIVATE,
    P.SHOP_ORDER,
    P.SUPPORT_USE,
  ]),
  [ROLES.ADMIN]: new Set([
    P.ADMIN_DASHBOARD,
    P.MEMBERS_VIEW,
    P.MEMBERS_CREATE,
    P.MEMBERS_EDIT,
    P.MEMBERS_CREDENTIALS,
    P.MEMBERS_ACCESS,
    P.JOIN_REQUESTS_REVIEW,
    P.KYC_REVIEW,
    P.WITHDRAWALS_REVIEW,
    P.FUND_REQUESTS_REVIEW,
    P.ORDERS_MANAGE,
    P.PRODUCTS_MANAGE,
    P.PAYOUTS_MANAGE,
    P.RANKS_MANAGE,
    P.SUPPORT_MANAGE,
    P.GENEALOGY_VIEW,
    P.ACTIVATIONS_MANAGE,
    P.REWARDS_MANAGE,
    P.MASTERS_MANAGE,
    P.TRANSACTIONS_VIEW,
    P.ENQUIRIES_MANAGE,
  ]),
});

// Per-member restrictions the admin can switch on (the "Block Member" screen). true = blocked.
// `login` is checked at sign-in and on every request; the others revoke individual permissions.
export const RESTRICTIONS = Object.freeze([
  { id: 'login', label: 'Login blocked', hint: 'The member cannot sign in to the member panel.' },
  {
    id: 'payout',
    label: 'View payout blocked',
    hint: 'Income reports and earnings are hidden from the member.',
  },
  {
    id: 'withdrawal',
    label: 'Withdrawal blocked',
    hint: 'The member cannot request withdrawals, transfer top-up funds or move income to top-up.',
  },
]);

export const NO_RESTRICTIONS = Object.freeze({ login: false, payout: false, withdrawal: false });

const REVOKED_BY = {
  payout: [P.INCOME_VIEW],
  withdrawal: [P.WALLET_WITHDRAW, P.WALLET_TRANSFER],
};

// subject: { role, restrictions? } — a session, or the principal resolved by the mock API
export function can(subject, permission) {
  if (!subject?.role || !ROLE_PERMISSIONS[subject.role]?.has(permission)) return false;
  const restrictions = subject.restrictions ?? NO_RESTRICTIONS;
  if (restrictions.login) return false;
  return !Object.entries(REVOKED_BY).some(
    ([key, revoked]) => restrictions[key] && revoked.includes(permission),
  );
}
