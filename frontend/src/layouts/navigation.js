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
  UserRound,
  Users,
  Wallet,
} from 'lucide-react';

import { ROUTES, toPath } from '@/config/constants';
import { INCENTIVE_TYPES } from '@/mocks/company';

const income = (id) => toPath(ROUTES.MEMBER_INCOME_TYPE, { incomeType: id });

// Sidebar structure for the member panel. Items with `children` render as collapsible groups.
export const MEMBER_NAV = [
  { label: 'Dashboard', icon: LayoutDashboard, to: ROUTES.MEMBER_DASHBOARD },
  {
    label: 'Account',
    icon: UserRound,
    children: [
      { label: 'My Profile', to: ROUTES.MEMBER_PROFILE },
      { label: 'Edit Profile', to: ROUTES.MEMBER_EDIT_PROFILE },
      { label: 'Upload KYC', to: ROUTES.MEMBER_KYC },
      { label: 'Change Password', to: ROUTES.MEMBER_CHANGE_PASSWORD },
      { label: 'Welcome Letter', to: ROUTES.MEMBER_WELCOME_LETTER },
    ],
  },
  {
    label: 'My Team',
    icon: Users,
    children: [
      { label: 'Genealogy Tree', to: ROUTES.MEMBER_GENEALOGY },
      { label: 'Direct Team', to: ROUTES.MEMBER_DIRECT_TEAM },
      { label: 'Left Team', to: ROUTES.MEMBER_LEFT_TEAM },
      { label: 'Right Team', to: ROUTES.MEMBER_RIGHT_TEAM },
      { label: 'All Downline', to: ROUTES.MEMBER_ALL_DOWNLINE },
      { label: 'Level Wise Downline', to: ROUTES.MEMBER_LEVEL_DOWNLINE },
      { label: 'Referral Link', to: ROUTES.MEMBER_REFERRAL },
    ],
  },
  {
    label: 'Income',
    icon: BadgeIndianRupee,
    children: [
      { label: 'Income Report', to: ROUTES.MEMBER_INCOME_REPORT, end: true },
      ...INCENTIVE_TYPES.map((type) => ({ label: type.name, to: income(type.id) })),
    ],
  },
  { label: 'Ranks & Rewards', icon: Award, to: ROUTES.MEMBER_RANKS },
  {
    label: 'My Wallet',
    icon: Wallet,
    children: [
      { label: 'Wallet Statement', to: ROUTES.MEMBER_WALLET, end: true },
      { label: 'Fund Request', to: ROUTES.MEMBER_FUND_REQUEST },
      { label: 'Fund Transfer', to: ROUTES.MEMBER_FUND_TRANSFER },
      { label: 'Withdrawal', to: ROUTES.MEMBER_WITHDRAW },
    ],
  },
  {
    label: 'Shopping',
    icon: ShoppingBag,
    children: [
      { label: 'Order Now', to: ROUTES.MEMBER_SHOP, end: true },
      { label: 'My Cart', to: ROUTES.MEMBER_CART },
      { label: 'My Orders', to: ROUTES.MEMBER_ORDERS },
    ],
  },
  { label: 'Support', icon: Headset, to: ROUTES.MEMBER_SUPPORT },
];

export const ADMIN_NAV = [
  { label: 'Dashboard', icon: LayoutDashboard, to: ROUTES.ADMIN_DASHBOARD },
  { label: 'Members', icon: Users, to: ROUTES.ADMIN_MEMBERS },
  { label: 'KYC Requests', icon: FileCheck2, to: ROUTES.ADMIN_KYC },
  {
    label: 'Finance',
    icon: HandCoins,
    children: [
      { label: 'Withdrawal Requests', to: ROUTES.ADMIN_WITHDRAWALS },
      { label: 'Fund Requests', to: ROUTES.ADMIN_FUND_REQUESTS },
      { label: 'Income & Payouts', to: ROUTES.ADMIN_PAYOUTS },
    ],
  },
  { label: 'Orders', icon: ClipboardList, to: ROUTES.ADMIN_ORDERS },
  { label: 'Products', icon: Package, to: ROUTES.ADMIN_PRODUCTS },
  { label: 'Rank Achievers', icon: ChartNoAxesCombined, to: ROUTES.ADMIN_RANKS },
  { label: 'Support Tickets', icon: Headset, to: ROUTES.ADMIN_SUPPORT },
];
