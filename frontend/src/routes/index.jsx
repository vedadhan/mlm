import { createBrowserRouter, Navigate } from 'react-router';

import Loader from '@/components/common/Loader/Loader';
import { ROLES, ROUTES } from '@/config/constants';
import AuthLayout from '@/layouts/AuthLayout/AuthLayout';
import { ADMIN_NAV, MEMBER_NAV } from '@/layouts/navigation';
import PanelLayout from '@/layouts/PanelLayout/PanelLayout';
import PublicLayout from '@/layouts/PublicLayout/PublicLayout';
import ErrorPage from '@/pages/ErrorPage/ErrorPage';
import RequireRole from '@/routes/RequireRole';

// Lazy page route. `handle` carries the panel title plus any page variant (read via useRouteHandle).
const page = (path, load, handle) => ({
  ...(path === null ? { index: true } : { path }),
  handle,
  lazy: async () => ({ Component: (await load()).default }),
});

const relative = (route, base) => route.slice(base.length + 1);
const m = (route) => relative(route, ROUTES.MEMBER);
const a = (route) => relative(route, ROUTES.ADMIN);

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
              }),
              page(m(ROUTES.MEMBER_PROFILE), () => import('@/pages/member/Profile/Profile'), {
                title: 'My Profile',
              }),
              page(m(ROUTES.MEMBER_EDIT_PROFILE), () => import('@/pages/member/EditProfile/EditProfile'), {
                title: 'Edit Profile',
              }),
              page(m(ROUTES.MEMBER_KYC), () => import('@/pages/member/Kyc/Kyc'), { title: 'Upload KYC' }),
              page(
                m(ROUTES.MEMBER_CHANGE_PASSWORD),
                () => import('@/pages/member/ChangePassword/ChangePassword'),
                {
                  title: 'Change Password',
                },
              ),
              page(
                m(ROUTES.MEMBER_WELCOME_LETTER),
                () => import('@/pages/member/WelcomeLetter/WelcomeLetter'),
                {
                  title: 'Welcome Letter',
                },
              ),
              page(m(ROUTES.MEMBER_GENEALOGY), () => import('@/pages/member/Genealogy/Genealogy'), {
                title: 'Genealogy Tree',
              }),
              page(m(ROUTES.MEMBER_DIRECT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Direct Team',
                variant: 'direct',
              }),
              page(m(ROUTES.MEMBER_LEFT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Left Team',
                variant: 'left',
              }),
              page(m(ROUTES.MEMBER_RIGHT_TEAM), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'Right Team',
                variant: 'right',
              }),
              page(m(ROUTES.MEMBER_ALL_DOWNLINE), () => import('@/pages/member/TeamList/TeamList'), {
                title: 'All Downline',
                variant: 'all',
              }),
              page(
                m(ROUTES.MEMBER_LEVEL_DOWNLINE),
                () => import('@/pages/member/LevelDownline/LevelDownline'),
                {
                  title: 'Level Wise Downline',
                },
              ),
              page(m(ROUTES.MEMBER_REFERRAL), () => import('@/pages/member/Referral/Referral'), {
                title: 'Referral Link',
              }),
              page(m(ROUTES.MEMBER_INCOME_REPORT), () => import('@/pages/member/Income/Income'), {
                title: 'Income Report',
              }),
              page(m(ROUTES.MEMBER_INCOME_TYPE), () => import('@/pages/member/Income/Income'), {
                title: 'Income',
              }),
              page(m(ROUTES.MEMBER_RANKS), () => import('@/pages/member/Ranks/Ranks'), {
                title: 'Ranks & Rewards',
              }),
              page(m(ROUTES.MEMBER_WALLET), () => import('@/pages/member/Wallet/Wallet'), {
                title: 'Wallet Statement',
              }),
              page(m(ROUTES.MEMBER_FUND_REQUEST), () => import('@/pages/member/FundRequest/FundRequest'), {
                title: 'Fund Request',
              }),
              page(m(ROUTES.MEMBER_FUND_TRANSFER), () => import('@/pages/member/FundTransfer/FundTransfer'), {
                title: 'Fund Transfer',
              }),
              page(m(ROUTES.MEMBER_WITHDRAW), () => import('@/pages/member/Withdraw/Withdraw'), {
                title: 'Withdrawal',
              }),
              page(m(ROUTES.MEMBER_SHOP), () => import('@/pages/member/Shop/Shop'), { title: 'Order Now' }),
              page(m(ROUTES.MEMBER_CART), () => import('@/pages/member/Cart/Cart'), { title: 'My Cart' }),
              page(m(ROUTES.MEMBER_ORDERS), () => import('@/pages/member/Orders/Orders'), {
                title: 'My Orders',
              }),
              page(m(ROUTES.MEMBER_SUPPORT), () => import('@/pages/member/Support/Support'), {
                title: 'Support',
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
            element: <PanelLayout nav={ADMIN_NAV} homeRoute={ROUTES.ADMIN_DASHBOARD} roleLabel="Admin" />,
            children: [
              { index: true, element: <Navigate to={ROUTES.ADMIN_DASHBOARD} replace /> },
              page(a(ROUTES.ADMIN_DASHBOARD), () => import('@/pages/admin/Dashboard/Dashboard'), {
                title: 'Admin Dashboard',
              }),
              page(a(ROUTES.ADMIN_MEMBERS), () => import('@/pages/admin/Members/Members'), {
                title: 'Members',
              }),
              page(a(ROUTES.ADMIN_KYC), () => import('@/pages/admin/Kyc/Kyc'), { title: 'KYC Requests' }),
              page(a(ROUTES.ADMIN_WITHDRAWALS), () => import('@/pages/admin/Withdrawals/Withdrawals'), {
                title: 'Withdrawal Requests',
              }),
              page(a(ROUTES.ADMIN_FUND_REQUESTS), () => import('@/pages/admin/FundRequests/FundRequests'), {
                title: 'Fund Requests',
              }),
              page(a(ROUTES.ADMIN_ORDERS), () => import('@/pages/admin/Orders/Orders'), { title: 'Orders' }),
              page(a(ROUTES.ADMIN_PRODUCTS), () => import('@/pages/admin/Products/Products'), {
                title: 'Products',
              }),
              page(a(ROUTES.ADMIN_PAYOUTS), () => import('@/pages/admin/Payouts/Payouts'), {
                title: 'Income & Payouts',
              }),
              page(a(ROUTES.ADMIN_RANKS), () => import('@/pages/admin/Ranks/Ranks'), {
                title: 'Rank Achievers',
              }),
              page(a(ROUTES.ADMIN_SUPPORT), () => import('@/pages/admin/Support/Support'), {
                title: 'Support Tickets',
              }),
            ],
          },
        ],
      },
    ],
  },
]);

export default router;
