import { createBrowserRouter, Navigate } from 'react-router';

import Loader from '@/components/common/Loader/Loader';
import { ROLES, ROUTES, toPath } from '@/config/constants';
import { PERMISSIONS as P } from '@/config/permissions';
import AuthLayout from '@/layouts/AuthLayout/AuthLayout';
import { ADMIN_NAV, MEMBER_NAV } from '@/layouts/navigation';
import { INCENTIVE_TYPES } from '@/config/company';
import PanelLayout from '@/layouts/PanelLayout/PanelLayout';
import PublicLayout from '@/layouts/PublicLayout/PublicLayout';
import ErrorPage from '@/pages/ErrorPage/ErrorPage';
import RequireRole from '@/routes/RequireRole';

// Lazy page route. `handle` carries the panel title, any page variant (read via useRouteHandle) and the
// permission PanelLayout checks before rendering the page.
const page = (path, load, handle) => ({
  ...(path === null ? { index: true } : { path }),
  handle,
  lazy: async () => ({ Component: (await load()).default }),
});

const relative = (route, base) => route.slice(base.length + 1);
const m = (route) => relative(route, ROUTES.MEMBER);
const a = (route) => relative(route, ROUTES.ADMIN);

const MASTERS = [
  ['banks', 'Manage Bank'],
  ['countries', 'Manage Country'],
  ['states', 'Manage State'],
  ['cities', 'Manage City'],
];

const router = createBrowserRouter([
  {
    errorElement: <ErrorPage />,
    hydrateFallbackElement: <Loader fullScreen />,
    children: [
      // ---------- Public website ----------
      {
        path: ROUTES.HOME,
        element: <PublicLayout />,
        children: [
          page(null, () => import('@/pages/public/Home/Home')),
          page(ROUTES.ABOUT, () => import('@/pages/public/About/About'), { section: 'about' }),
          page(ROUTES.MISSION, () => import('@/pages/public/About/About'), { section: 'mission' }),
          page(ROUTES.VISION, () => import('@/pages/public/About/About'), { section: 'vision' }),
          page(ROUTES.PRODUCTS, () => import('@/pages/public/Products/Products')),
          page(ROUTES.PRODUCT_DETAIL, () => import('@/pages/public/ProductDetail/ProductDetail')),
          page(ROUTES.BUSINESS_PLAN, () => import('@/pages/public/BusinessPlan/BusinessPlan')),
          page(ROUTES.CONTACT, () => import('@/pages/public/Contact/Contact')),
          page('*', () => import('@/pages/NotFound/NotFound')),
        ],
      },

      // ---------- Auth ----------
      {
        element: <AuthLayout />,
        children: [
          page(ROUTES.LOGIN, () => import('@/pages/auth/Login/Login')),
          page(ROUTES.FORGOT_PASSWORD, () => import('@/pages/auth/ForgotPassword/ForgotPassword')),
          page(ROUTES.ADMIN_LOGIN, () => import('@/pages/auth/AdminLogin/AdminLogin')),
        ],
      },
      page(ROUTES.REGISTER, () => import('@/pages/auth/Register/Register')),

      // ---------- Member panel ----------
      {
        path: ROUTES.MEMBER,
        element: <RequireRole role={ROLES.MEMBER} />,
        children: [
          {
            element: (
              <PanelLayout nav={MEMBER_NAV} homeRoute={ROUTES.MEMBER_DASHBOARD} roleLabel="Member" showCart />
            ),
            children: [
              { index: true, element: <Navigate to={ROUTES.MEMBER_DASHBOARD} replace /> },
              page(m(ROUTES.MEMBER_DASHBOARD), () => import('@/pages/member/Dashboard/Dashboard'), {
                title: 'Dashboard',
                permission: P.PROFILE_VIEW,
              }),
              page(m(ROUTES.MEMBER_PROFILE), () => import('@/pages/member/Profile/Profile'), {
                title: 'My Profile',
                permission: P.PROFILE_VIEW,
              }),
              page(m(ROUTES.MEMBER_EDIT_PROFILE), () => import('@/pages/member/EditProfile/EditProfile'), {
                title: 'Edit Profile',
                permission: P.PROFILE_EDIT,
              }),
              page(m(ROUTES.MEMBER_KYC), () => import('@/pages/member/Kyc/Kyc'), {
                title: 'Upload KYC',
                permission: P.KYC_UPLOAD,
              }),
              page(
                m(ROUTES.MEMBER_CHANGE_PASSWORD),
                () => import('@/pages/member/ChangePassword/ChangePassword'),
                {
                  title: 'Change Password',
                  permission: P.PASSWORD_CHANGE,
                },
              ),
              page(
                m(ROUTES.MEMBER_WELCOME_LETTER),
                () => import('@/pages/member/WelcomeLetter/WelcomeLetter'),
                {
                  title: 'Welcome Letter',
                  permission: P.PROFILE_VIEW,
                },
              ),
              page(m(ROUTES.MEMBER_ID_CARD), () => import('@/pages/member/IdCard/IdCard'), {
                title: 'ID Card',
                permission: P.PROFILE_VIEW,
              }),
              page(m(ROUTES.MEMBER_ACTIVATE), () => import('@/pages/member/ActivateId/ActivateId'), {
                title: 'Activate ID',
                permission: P.ID_ACTIVATE,
              }),
              page(m(ROUTES.MEMBER_TOPUP_WALLET), () => import('@/pages/member/TopupWallet/TopupWallet'), {
                title: 'Top-up Wallet',
                permission: P.WALLET_VIEW,
              }),
              page(
                m(ROUTES.MEMBER_SHOPPING_WALLET),
                () => import('@/pages/member/ShoppingWallet/ShoppingWallet'),
                {
                  title: 'Shopping Wallet',
                  permission: P.WALLET_VIEW,
                },
              ),
              page(
                m(ROUTES.MEMBER_INCOME_TO_TOPUP),
                () => import('@/pages/member/IncomeToTopup/IncomeToTopup'),
                {
                  title: 'Income to Top-up',
                  permission: P.WALLET_TRANSFER,
                },
              ),
              page(m(ROUTES.MEMBER_GENEALOGY), () => import('@/pages/member/Genealogy/Genealogy'), {
                title: 'Genealogy Tree',
                permission: P.TEAM_VIEW,
              }),
              page(m(ROUTES.MEMBER_DIRECT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Direct Team',
                permission: P.TEAM_VIEW,
                variant: 'direct',
              }),
              page(m(ROUTES.MEMBER_LEFT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Left Team',
                permission: P.TEAM_VIEW,
                variant: 'left',
              }),
              page(m(ROUTES.MEMBER_RIGHT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Right Team',
                permission: P.TEAM_VIEW,
                variant: 'right',
              }),
              page(m(ROUTES.MEMBER_ALL_DOWNLINE), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'All Downline',
                permission: P.TEAM_VIEW,
                variant: 'all',
              }),
              page(
                m(ROUTES.MEMBER_LEVEL_DOWNLINE),
                () => import('@/pages/member/LevelDownline/LevelDownline'),
                {
                  title: 'Level Wise Downline',
                  permission: P.TEAM_VIEW,
                },
              ),
              page(m(ROUTES.MEMBER_REFERRAL), () => import('@/pages/member/Referral/Referral'), {
                title: 'Referral Link',
                permission: P.TEAM_REFER,
              }),
              page(m(ROUTES.MEMBER_INCOME_REPORT), () => import('@/pages/member/Income/Income'), {
                title: 'Income Report',
                permission: P.INCOME_VIEW,
              }),
              page(m(ROUTES.MEMBER_INCOME_TYPE), () => import('@/pages/member/Income/Income'), {
                title: 'Income',
                permission: P.INCOME_VIEW,
              }),
              page(m(ROUTES.MEMBER_RANKS), () => import('@/pages/member/Ranks/Ranks'), {
                title: 'Ranks & Rewards',
                permission: P.RANKS_VIEW,
              }),
              page(m(ROUTES.MEMBER_WALLET), () => import('@/pages/member/Wallet/Wallet'), {
                title: 'Income Wallet',
                permission: P.WALLET_VIEW,
              }),
              page(m(ROUTES.MEMBER_FUND_REQUEST), () => import('@/pages/member/FundRequest/FundRequest'), {
                title: 'Top-up Request',
                permission: P.WALLET_FUND_REQUEST,
              }),
              page(m(ROUTES.MEMBER_FUND_TRANSFER), () => import('@/pages/member/FundTransfer/FundTransfer'), {
                title: 'Top-up Transfer',
                permission: P.WALLET_TRANSFER,
              }),
              page(m(ROUTES.MEMBER_WITHDRAW), () => import('@/pages/member/Withdraw/Withdraw'), {
                title: 'Withdrawal',
                permission: P.WALLET_WITHDRAW,
              }),
              page(m(ROUTES.MEMBER_SHOP), () => import('@/pages/member/Shop/Shop'), {
                title: 'Order Now',
                permission: P.SHOP_ORDER,
              }),
              page(m(ROUTES.MEMBER_CART), () => import('@/pages/member/Cart/Cart'), {
                title: 'My Cart',
                permission: P.SHOP_ORDER,
              }),
              page(m(ROUTES.MEMBER_ORDERS), () => import('@/pages/member/Orders/Orders'), {
                title: 'My Orders',
                permission: P.SHOP_ORDER,
              }),
              page(m(ROUTES.MEMBER_SUPPORT), () => import('@/pages/member/Support/Support'), {
                title: 'Support',
                permission: P.SUPPORT_USE,
              }),
            ],
          },
        ],
      },

      // ---------- Admin panel ----------
      {
        path: ROUTES.ADMIN,
        element: <RequireRole role={ROLES.ADMIN} />,
        children: [
          {
            element: (
              <PanelLayout
                nav={ADMIN_NAV}
                homeRoute={ROUTES.ADMIN_DASHBOARD}
                roleLabel="Admin"
                theme="admin"
              />
            ),
            children: [
              { index: true, element: <Navigate to={ROUTES.ADMIN_DASHBOARD} replace /> },
              page(a(ROUTES.ADMIN_DASHBOARD), () => import('@/pages/admin/Dashboard/Dashboard'), {
                title: 'Dashboard',
                permission: P.ADMIN_DASHBOARD,
              }),
              page(a(ROUTES.ADMIN_RANKS), () => import('@/pages/admin/Ranks/Ranks'), {
                title: 'Reward Achievers',
                permission: P.RANKS_MANAGE,
              }),
              page(
                a(ROUTES.ADMIN_REWARD_DELIVERY),
                () => import('@/pages/admin/RewardDelivery/RewardDelivery'),
                {
                  title: 'Deliver Reward',
                  permission: P.REWARDS_MANAGE,
                },
              ),
              page(a(ROUTES.ADMIN_ACTIVATE), () => import('@/pages/admin/Activate/Activate'), {
                title: 'Activate Member',
                permission: P.ACTIVATIONS_MANAGE,
              }),
              page(a(ROUTES.ADMIN_ACTIVATION_REPORT), () => import('@/pages/admin/Activations/Activations'), {
                title: 'Activation Report',
                permission: P.ACTIVATIONS_MANAGE,
                variant: 'report',
              }),
              page(a(ROUTES.ADMIN_PACKAGE_DELIVERY), () => import('@/pages/admin/Activations/Activations'), {
                title: 'Package Deliver Report',
                permission: P.ACTIVATIONS_MANAGE,
                variant: 'delivery',
              }),
              page(a(ROUTES.ADMIN_FUND_REQUESTS), () => import('@/pages/admin/FundRequests/FundRequests'), {
                title: 'Wallet Approve',
                permission: P.FUND_REQUESTS_REVIEW,
                variant: 'pending',
              }),
              page(a(ROUTES.ADMIN_FUND_REJECTED), () => import('@/pages/admin/FundRequests/FundRequests'), {
                title: 'Fund Rejected',
                permission: P.FUND_REQUESTS_REVIEW,
                variant: 'rejected',
              }),
              ...MASTERS.map(([id, title]) =>
                page(
                  a(toPath(ROUTES.ADMIN_MASTER, { master: id })),
                  () => import('@/pages/admin/Masters/Masters'),
                  {
                    title,
                    permission: P.MASTERS_MANAGE,
                    variant: id,
                  },
                ),
              ),
              page(a(ROUTES.ADMIN_PRODUCTS), () => import('@/pages/admin/Products/Products'), {
                title: 'Products',
                permission: P.PRODUCTS_MANAGE,
              }),
              page(a(ROUTES.ADMIN_PACKAGES), () => import('@/pages/admin/Packages/Packages'), {
                title: 'Joining Packages',
                permission: P.MASTERS_MANAGE,
              }),
              page(a(ROUTES.ADMIN_INCOME), () => import('@/pages/admin/IncomeReport/IncomeReport'), {
                title: 'Income Detail',
                permission: P.PAYOUTS_MANAGE,
              }),
              ...INCENTIVE_TYPES.map((type) =>
                page(
                  a(toPath(ROUTES.ADMIN_INCOME_TYPE, { incomeType: type.id })),
                  () => import('@/pages/admin/IncomeReport/IncomeReport'),
                  { title: type.name, permission: P.PAYOUTS_MANAGE, variant: type.id },
                ),
              ),
              page(a(ROUTES.ADMIN_MEMBERS), () => import('@/pages/admin/Members/Members'), {
                title: 'Member Report',
                permission: P.MEMBERS_VIEW,
              }),
              page(a(ROUTES.ADMIN_MEMBER_CREATE), () => import('@/pages/admin/MemberCreate/MemberCreate'), {
                title: 'Add Member',
                permission: P.MEMBERS_CREATE,
              }),
              page(a(ROUTES.ADMIN_MEMBER_EDIT), () => import('@/pages/admin/MemberEdit/MemberEdit'), {
                title: 'Edit Member Profile',
                permission: P.MEMBERS_EDIT,
              }),
              page(a(ROUTES.ADMIN_MEMBER_ACCESS), () => import('@/pages/admin/MemberAccess/MemberAccess'), {
                title: 'Block Member',
                permission: P.MEMBERS_ACCESS,
              }),
              page(a(ROUTES.ADMIN_MEMBER_MANAGE), () => import('@/pages/admin/MemberManage/MemberManage'), {
                title: 'Manage Member',
                permission: P.MEMBERS_EDIT,
              }),
              page(a(ROUTES.ADMIN_JOIN_REQUESTS), () => import('@/pages/admin/JoinRequests/JoinRequests'), {
                title: 'Join Requests',
                permission: P.JOIN_REQUESTS_REVIEW,
              }),
              page(a(ROUTES.ADMIN_GENEALOGY), () => import('@/pages/admin/Genealogy/Genealogy'), {
                title: 'Member Genealogy',
                permission: P.GENEALOGY_VIEW,
              }),
              page(
                a(ROUTES.ADMIN_LEVEL_DOWNLINE),
                () => import('@/pages/admin/LevelDownline/LevelDownline'),
                {
                  title: 'Level Wise Downline',
                  permission: P.GENEALOGY_VIEW,
                },
              ),
              page(a(ROUTES.ADMIN_PAYOUTS), () => import('@/pages/admin/Payouts/Payouts'), {
                title: 'Make Payment',
                permission: P.PAYOUTS_MANAGE,
              }),
              page(a(ROUTES.ADMIN_WITHDRAWALS), () => import('@/pages/admin/Withdrawals/Withdrawals'), {
                title: 'Withdrawal Requests',
                permission: P.WITHDRAWALS_REVIEW,
                variant: 'pending',
              }),
              page(a(ROUTES.ADMIN_PAID_PAYMENTS), () => import('@/pages/admin/Withdrawals/Withdrawals'), {
                title: 'Paid Payment',
                permission: P.WITHDRAWALS_REVIEW,
                variant: 'approved',
              }),
              page(a(ROUTES.ADMIN_TRANSACTIONS), () => import('@/pages/admin/Transactions/Transactions'), {
                title: 'All Transaction',
                permission: P.TRANSACTIONS_VIEW,
              }),
              page(a(ROUTES.ADMIN_RUNNING_INCOME), () => import('@/pages/admin/IncomeReport/IncomeReport'), {
                title: 'Running Income',
                permission: P.PAYOUTS_MANAGE,
                variant: 'running',
              }),
              page(
                a(ROUTES.ADMIN_UPCOMING_PAYMENTS),
                () => import('@/pages/admin/UpcomingPayments/UpcomingPayments'),
                {
                  title: 'Upcoming Payment View',
                  permission: P.PAYOUTS_MANAGE,
                },
              ),
              page(a(ROUTES.ADMIN_ORDERS), () => import('@/pages/admin/Orders/Orders'), {
                title: 'Orders',
                permission: P.ORDERS_MANAGE,
              }),
              page(a(ROUTES.ADMIN_KYC), () => import('@/pages/admin/Kyc/Kyc'), {
                title: 'Get Document KYC',
                permission: P.KYC_REVIEW,
                variant: 'pending',
              }),
              page(a(ROUTES.ADMIN_KYC_VERIFIED), () => import('@/pages/admin/Kyc/Kyc'), {
                title: 'Get Verified KYC',
                permission: P.KYC_REVIEW,
                variant: 'approved',
              }),
              page(a(ROUTES.ADMIN_KYC_REJECTED), () => import('@/pages/admin/Kyc/Kyc'), {
                title: 'Get Rejected KYC',
                permission: P.KYC_REVIEW,
                variant: 'rejected',
              }),
              page(a(ROUTES.ADMIN_SUPPORT), () => import('@/pages/admin/Support/Support'), {
                title: 'Complaints',
                permission: P.SUPPORT_MANAGE,
                variant: 'complaint',
              }),
              page(a(ROUTES.ADMIN_SUGGESTIONS), () => import('@/pages/admin/Support/Support'), {
                title: 'Suggestions',
                permission: P.SUPPORT_MANAGE,
                variant: 'suggestion',
              }),
              page(a(ROUTES.ADMIN_ENQUIRIES), () => import('@/pages/admin/Enquiries/Enquiries'), {
                title: 'View Enquiry',
                permission: P.ENQUIRIES_MANAGE,
              }),
            ],
          },
        ],
      },
    ],
  },
]);

export default router;
