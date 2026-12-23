import {
  Award,
  BadgeIndianRupee,
  ChartNoAxesCombined,
  ClipboardList,
  FileCheck2,
  HandCoins,
  Headset,
  LayoutDashboard,
  Package,
  ShoppingBag,
  UserPlus,
  UserRound,
  Users,
  Wallet,
} from 'lucide-react';

import { ROUTES, toPath } from '@/config/constants';
import { PERMISSIONS as P } from '@/config/permissions';
import { INCENTIVE_TYPES } from '@/mocks/company';

const income = (id) => toPath(ROUTES.MEMBER_INCOME_TYPE, { incomeType: id });

// Sidebar structure for the member panel. Items with `children` render as collapsible groups.
// `permission` hides an item (and PanelLayout refuses its route) for users who lack it — see config/permissions.
export const MEMBER_NAV = [
  { label: 'Dashboard', icon: LayoutDashboard, to: ROUTES.MEMBER_DASHBOARD, permission: P.PROFILE_VIEW },
  {
    label: 'Account',
    icon: UserRound,
    children: [
      { label: 'My Profile', to: ROUTES.MEMBER_PROFILE, permission: P.PROFILE_VIEW },
      { label: 'Edit Profile', to: ROUTES.MEMBER_EDIT_PROFILE, permission: P.PROFILE_EDIT },
      { label: 'Upload KYC', to: ROUTES.MEMBER_KYC, permission: P.KYC_UPLOAD },
      { label: 'Change Password', to: ROUTES.MEMBER_CHANGE_PASSWORD, permission: P.PASSWORD_CHANGE },
      { label: 'Welcome Letter', to: ROUTES.MEMBER_WELCOME_LETTER, permission: P.PROFILE_VIEW },
    ],
  },
  {
    label: 'My Team',
    icon: Users,
    children: [
      { label: 'Genealogy Tree', to: ROUTES.MEMBER_GENEALOGY, permission: P.TEAM_VIEW },
      { label: 'Direct Team', to: ROUTES.MEMBER_DIRECT_TEAM, permission: P.TEAM_VIEW },
      { label: 'Left Team', to: ROUTES.MEMBER_LEFT_TEAM, permission: P.TEAM_VIEW },
      { label: 'Right Team', to: ROUTES.MEMBER_RIGHT_TEAM, permission: P.TEAM_VIEW },
      { label: 'All Downline', to: ROUTES.MEMBER_ALL_DOWNLINE, permission: P.TEAM_VIEW },
      { label: 'Level Wise Downline', to: ROUTES.MEMBER_LEVEL_DOWNLINE, permission: P.TEAM_VIEW },
      { label: 'Referral Link', to: ROUTES.MEMBER_REFERRAL, permission: P.TEAM_REFER },
    ],
  },
  {
    label: 'Income',
    icon: BadgeIndianRupee,
    children: [
      { label: 'Income Report', to: ROUTES.MEMBER_INCOME_REPORT, end: true, permission: P.INCOME_VIEW },
      ...INCENTIVE_TYPES.map((type) => ({
        label: type.name,
        to: income(type.id),
        permission: P.INCOME_VIEW,
      })),
    ],
  },
  { label: 'Ranks & Rewards', icon: Award, to: ROUTES.MEMBER_RANKS, permission: P.RANKS_VIEW },
  {
    label: 'My Wallet',
    icon: Wallet,
    children: [
      { label: 'Wallet Statement', to: ROUTES.MEMBER_WALLET, end: true, permission: P.WALLET_VIEW },
      { label: 'Fund Request', to: ROUTES.MEMBER_FUND_REQUEST, permission: P.WALLET_FUND_REQUEST },
      { label: 'Fund Transfer', to: ROUTES.MEMBER_FUND_TRANSFER, permission: P.WALLET_TRANSFER },
      { label: 'Withdrawal', to: ROUTES.MEMBER_WITHDRAW, permission: P.WALLET_WITHDRAW },
    ],
  },
  {
    label: 'Shopping',
    icon: ShoppingBag,
    children: [
      { label: 'Order Now', to: ROUTES.MEMBER_SHOP, end: true, permission: P.SHOP_ORDER },
      { label: 'My Cart', to: ROUTES.MEMBER_CART, permission: P.SHOP_ORDER },
      { label: 'My Orders', to: ROUTES.MEMBER_ORDERS, permission: P.SHOP_ORDER },
    ],
  },
  { label: 'Support', icon: Headset, to: ROUTES.MEMBER_SUPPORT, permission: P.SUPPORT_USE },
];

export const ADMIN_NAV = [
  { label: 'Dashboard', icon: LayoutDashboard, to: ROUTES.ADMIN_DASHBOARD, permission: P.ADMIN_DASHBOARD },
  {
    label: 'Members',
    icon: Users,
    children: [
      { label: 'All Members', to: ROUTES.ADMIN_MEMBERS, end: true, permission: P.MEMBERS_VIEW },
      { label: 'Add Member', to: ROUTES.ADMIN_MEMBER_CREATE, permission: P.MEMBERS_CREATE },
    ],
  },
  {
    label: 'Join Requests',
    icon: UserPlus,
    to: ROUTES.ADMIN_JOIN_REQUESTS,
    permission: P.JOIN_REQUESTS_REVIEW,
  },
  { label: 'KYC Requests', icon: FileCheck2, to: ROUTES.ADMIN_KYC, permission: P.KYC_REVIEW },
  {
    label: 'Finance',
    icon: HandCoins,
    children: [
      { label: 'Withdrawal Requests', to: ROUTES.ADMIN_WITHDRAWALS, permission: P.WITHDRAWALS_REVIEW },
      { label: 'Fund Requests', to: ROUTES.ADMIN_FUND_REQUESTS, permission: P.FUND_REQUESTS_REVIEW },
      { label: 'Income & Payouts', to: ROUTES.ADMIN_PAYOUTS, permission: P.PAYOUTS_MANAGE },
    ],
  },
  { label: 'Orders', icon: ClipboardList, to: ROUTES.ADMIN_ORDERS, permission: P.ORDERS_MANAGE },
  { label: 'Products', icon: Package, to: ROUTES.ADMIN_PRODUCTS, permission: P.PRODUCTS_MANAGE },
  { label: 'Rank Achievers', icon: ChartNoAxesCombined, to: ROUTES.ADMIN_RANKS, permission: P.RANKS_MANAGE },
  { label: 'Support Tickets', icon: Headset, to: ROUTES.ADMIN_SUPPORT, permission: P.SUPPORT_MANAGE },
];

// Keeps the items the current user may open; groups left without children disappear
export const filterNav = (items, can) =>
  items.flatMap((item) => {
    if (!item.children) return !item.permission || can(item.permission) ? [item] : [];
    const children = filterNav(item.children, can);
    return children.length ? [{ ...item, children }] : [];
  });
