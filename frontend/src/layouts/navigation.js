import {
  Award,
  BadgeIndianRupee,
  Building2,
  ClipboardList,
  FileCheck2,
  Headset,
  House,
  LayoutDashboard,
  ShoppingBag,
  UserRound,
  Users,
  Wallet,
  Zap,
} from 'lucide-react';

import { ROUTES, toPath } from '@/config/constants';
import { PERMISSIONS as P } from '@/config/permissions';
import { INCENTIVE_TYPES } from '@/config/company';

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
      { label: 'ID Card', to: ROUTES.MEMBER_ID_CARD, permission: P.PROFILE_VIEW },
      { label: 'Upload KYC', to: ROUTES.MEMBER_KYC, permission: P.KYC_UPLOAD },
      { label: 'Change Password', to: ROUTES.MEMBER_CHANGE_PASSWORD, permission: P.PASSWORD_CHANGE },
      { label: 'Welcome Letter', to: ROUTES.MEMBER_WELCOME_LETTER, permission: P.PROFILE_VIEW },
    ],
  },
  // Top-up (activation) wallet: filled by fund requests, spent on activating IDs
  {
    label: 'Activation',
    icon: Zap,
    children: [
      { label: 'Activate ID', to: ROUTES.MEMBER_ACTIVATE, permission: P.ID_ACTIVATE },
      { label: 'Top-up Request', to: ROUTES.MEMBER_FUND_REQUEST, permission: P.WALLET_FUND_REQUEST },
      { label: 'Top-up Wallet', to: ROUTES.MEMBER_TOPUP_WALLET, permission: P.WALLET_VIEW },
      { label: 'Top-up Transfer', to: ROUTES.MEMBER_FUND_TRANSFER, permission: P.WALLET_TRANSFER },
      { label: 'Income to Top-up', to: ROUTES.MEMBER_INCOME_TO_TOPUP, permission: P.WALLET_TRANSFER },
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
        incentive: type.id,
        permission: P.INCOME_VIEW,
      })),
    ],
  },
  { label: 'Ranks & Rewards', icon: Award, to: ROUTES.MEMBER_RANKS, permission: P.RANKS_VIEW },
  {
    label: 'Income Wallet',
    icon: Wallet,
    children: [
      { label: 'Wallet Statement', to: ROUTES.MEMBER_WALLET, end: true, permission: P.WALLET_VIEW },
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
      { label: 'Shopping Wallet', to: ROUTES.MEMBER_SHOPPING_WALLET, permission: P.WALLET_VIEW },
    ],
  },
  { label: 'Support', icon: Headset, to: ROUTES.MEMBER_SUPPORT, permission: P.SUPPORT_USE },
];

const master = (id) => toPath(ROUTES.ADMIN_MASTER, { master: id });
const adminIncome = (id) => toPath(ROUTES.ADMIN_INCOME_TYPE, { incomeType: id });

// Grouped like a classic MLM admin panel: Achiever, Activation, Company, Income, Member, Payment, Report,
// KYC and Support.
export const ADMIN_NAV = [
  { label: 'Home', icon: House, to: ROUTES.ADMIN_DASHBOARD, permission: P.ADMIN_DASHBOARD },
  {
    label: 'Achiever',
    icon: Award,
    children: [
      { label: 'Reward Achievers', to: ROUTES.ADMIN_RANKS, end: true, permission: P.RANKS_MANAGE },
      { label: 'Deliver Reward', to: ROUTES.ADMIN_REWARD_DELIVERY, permission: P.REWARDS_MANAGE },
    ],
  },
  {
    label: 'Activation',
    icon: Zap,
    children: [
      { label: 'Activate Member', to: ROUTES.ADMIN_ACTIVATE, permission: P.ACTIVATIONS_MANAGE },
      { label: 'Activation Report', to: ROUTES.ADMIN_ACTIVATION_REPORT, permission: P.ACTIVATIONS_MANAGE },
      {
        label: 'Wallet Approve',
        to: ROUTES.ADMIN_FUND_REQUESTS,
        end: true,
        permission: P.FUND_REQUESTS_REVIEW,
      },
      { label: 'Fund Rejected', to: ROUTES.ADMIN_FUND_REJECTED, permission: P.FUND_REQUESTS_REVIEW },
    ],
  },
  {
    label: 'Company',
    icon: Building2,
    children: [
      { label: 'Manage Bank', to: master('banks'), permission: P.MASTERS_MANAGE },
      { label: 'Manage Country', to: master('countries'), permission: P.MASTERS_MANAGE },
      { label: 'Manage State', to: master('states'), permission: P.MASTERS_MANAGE },
      { label: 'Manage City', to: master('cities'), permission: P.MASTERS_MANAGE },
      { label: 'Products', to: ROUTES.ADMIN_PRODUCTS, permission: P.PRODUCTS_MANAGE },
      { label: 'Joining Packages', to: ROUTES.ADMIN_PACKAGES, permission: P.MASTERS_MANAGE },
    ],
  },
  {
    label: 'Income',
    icon: BadgeIndianRupee,
    children: [
      { label: 'Income Detail', to: ROUTES.ADMIN_INCOME, end: true, permission: P.PAYOUTS_MANAGE },
      ...INCENTIVE_TYPES.map((type) => ({
        label: type.name,
        to: adminIncome(type.id),
        incentive: type.id,
        permission: P.PAYOUTS_MANAGE,
      })),
    ],
  },
  {
    label: 'Member',
    icon: Users,
    children: [
      { label: 'Add Member', to: ROUTES.ADMIN_MEMBER_CREATE, permission: P.MEMBERS_CREATE },
      { label: 'Member Report', to: ROUTES.ADMIN_MEMBERS, end: true, permission: P.MEMBERS_VIEW },
      { label: 'Edit Member Profile', to: ROUTES.ADMIN_MEMBER_EDIT, permission: P.MEMBERS_EDIT },
      { label: 'Block Member', to: ROUTES.ADMIN_MEMBER_ACCESS, permission: P.MEMBERS_ACCESS },
      { label: 'Join Requests', to: ROUTES.ADMIN_JOIN_REQUESTS, permission: P.JOIN_REQUESTS_REVIEW },
      { label: 'Member Genealogy', to: ROUTES.ADMIN_GENEALOGY, permission: P.GENEALOGY_VIEW },
      { label: 'Level Wise Downline', to: ROUTES.ADMIN_LEVEL_DOWNLINE, permission: P.GENEALOGY_VIEW },
    ],
  },
  {
    label: 'Payment',
    icon: Wallet,
    children: [
      { label: 'Make Payment', to: ROUTES.ADMIN_PAYOUTS, permission: P.PAYOUTS_MANAGE },
      { label: 'Withdrawal Requests', to: ROUTES.ADMIN_WITHDRAWALS, permission: P.WITHDRAWALS_REVIEW },
      { label: 'Paid Payment', to: ROUTES.ADMIN_PAID_PAYMENTS, permission: P.WITHDRAWALS_REVIEW },
      { label: 'All Transaction', to: ROUTES.ADMIN_TRANSACTIONS, permission: P.TRANSACTIONS_VIEW },
      { label: 'Running Income', to: ROUTES.ADMIN_RUNNING_INCOME, permission: P.PAYOUTS_MANAGE },
      { label: 'Upcoming Payment View', to: ROUTES.ADMIN_UPCOMING_PAYMENTS, permission: P.PAYOUTS_MANAGE },
    ],
  },
  {
    label: 'Report',
    icon: ClipboardList,
    children: [
      { label: 'Orders', to: ROUTES.ADMIN_ORDERS, permission: P.ORDERS_MANAGE },
      {
        label: 'Package Deliver Report',
        to: ROUTES.ADMIN_PACKAGE_DELIVERY,
        permission: P.ACTIVATIONS_MANAGE,
      },
    ],
  },
  {
    label: 'KYC',
    icon: FileCheck2,
    children: [
      { label: 'Get Document KYC', to: ROUTES.ADMIN_KYC, end: true, permission: P.KYC_REVIEW },
      { label: 'Get Verified KYC', to: ROUTES.ADMIN_KYC_VERIFIED, permission: P.KYC_REVIEW },
      { label: 'Get Rejected KYC', to: ROUTES.ADMIN_KYC_REJECTED, permission: P.KYC_REVIEW },
    ],
  },
  {
    label: 'Support',
    icon: Headset,
    children: [
      { label: 'Complaints', to: ROUTES.ADMIN_SUPPORT, end: true, permission: P.SUPPORT_MANAGE },
      { label: 'Suggestions', to: ROUTES.ADMIN_SUGGESTIONS, permission: P.SUPPORT_MANAGE },
      { label: 'View Enquiry', to: ROUTES.ADMIN_ENQUIRIES, permission: P.ENQUIRIES_MANAGE },
    ],
  },
];

// Keeps the items the current user may open; groups left without children disappear
// `shows` tells whether an income type is in use; the optional bonuses are hidden while switched off.
export const filterNav = (items, can, shows = () => true) =>
  items.flatMap((item) => {
    if (item.incentive && !shows(item.incentive)) return [];
    if (!item.children) return !item.permission || can(item.permission) ? [item] : [];
    const children = filterNav(item.children, can, shows);
    return children.length ? [{ ...item, children }] : [];
  });
