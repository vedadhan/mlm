import { createApi, fakeBaseQuery } from '@reduxjs/toolkit/query/react';

import activationService from '@/services/activationService';
import adminService from '@/services/adminService';
import authService from '@/services/authService';
import incomeService from '@/services/incomeService';
import memberService from '@/services/memberService';
import shopService from '@/services/shopService';
import supportService from '@/services/supportService';
import teamService from '@/services/teamService';
import walletService from '@/services/walletService';

// RTK Query owns all server state. The services stay the transport layer (axios), so
// each endpoint just calls one service function. Services reject with { status, message }, which becomes
// the query/mutation error as-is.
const call = (request) => async (arg) => {
  try {
    return { data: await request(arg) };
  } catch (error) {
    return { error };
  }
};

// Cache tags. Every query provides the tags of the data it reads; every mutation invalidates the tags of the
// data it changes, so open screens refresh themselves (e.g. approving a withdrawal updates the wallet,
// transactions and dashboard).
const TAGS = [
  'Dashboard',
  'Members',
  'JoinRequests',
  'Withdrawals',
  'FundRequests',
  'Orders',
  'Products',
  'Incomes',
  'Tickets',
  'Activations',
  'Rewards',
  'Masters',
  'Enquiries',
  'Wallet',
  'Config',
];

const query = (request, tags) => ({ queryFn: call(request), providesTags: tags });
const mutation = (request, tags) => ({ queryFn: call(request), invalidatesTags: [...tags, 'Dashboard'] });

export const api = createApi({
  reducerPath: 'api',
  baseQuery: fakeBaseQuery(),
  tagTypes: TAGS,
  // Other people change this data too, so screens re-check on mount (cached data shows instantly meanwhile)
  refetchOnMountOrArgChange: true,
  endpoints: (build) => ({
    // ---------- public / auth ----------
    getConfig: build.query(query(() => shopService.getConfig(), ['Config'])),
    getProducts: build.query(query((filters) => shopService.getProducts(filters), ['Products'])),
    getProduct: build.query(query((id) => shopService.getProduct(id), ['Products'])),
    lookupMember: build.query(query((id) => teamService.lookupMember(id), ['Members'])),
    getCompanyBanks: build.query(query(() => supportService.getCompanyBanks(), ['Masters'])),
    submitJoinRequest: build.mutation(
      mutation((form) => authService.submitJoinRequest(form), ['JoinRequests']),
    ),
    forgotPassword: build.mutation(mutation((form) => authService.forgotPassword(form), ['Tickets'])),
    changePassword: build.mutation(mutation((form) => authService.changePassword(form), ['Members'])),
    sendEnquiry: build.mutation(mutation((form) => supportService.sendEnquiry(form), ['Enquiries'])),

    // ---------- member ----------
    getProfile: build.query(query((id) => memberService.getProfile(id), ['Members'])),
    getMemberDashboard: build.query(
      query((id) => memberService.getDashboard(id), ['Dashboard', 'Members', 'Wallet', 'Incomes', 'Orders']),
    ),
    getRankProgress: build.query(query((id) => memberService.getRankProgress(id), ['Members'])),
    updateProfile: build.mutation(
      mutation(({ id, changes }) => memberService.updateProfile(id, changes), ['Members']),
    ),
    uploadKyc: build.mutation(
      mutation(({ id, documentId, file }) => memberService.uploadKyc(id, documentId, file), ['Members']),
    ),

    getTree: build.query(query(({ rootId, depth }) => teamService.getTree(rootId, depth), ['Members'])),
    getDownline: build.query(
      query(({ memberId, side }) => teamService.getDownline(memberId, side), ['Members']),
    ),
    getDirect: build.query(query((id) => teamService.getDirect(id), ['Members'])),
    getLevelWise: build.query(query((id) => teamService.getLevelWise(id), ['Members'])),

    getIncomes: build.query(
      query(({ memberId, ...filters }) => incomeService.list(memberId, filters), ['Incomes']),
    ),
    getMatching: build.query(query((id) => incomeService.matching(id), ['Incomes'])),

    getWalletSummary: build.query(query((id) => walletService.getSummary(id), ['Wallet'])),
    getLedger: build.query(query((id) => walletService.getLedger(id), ['Wallet'])),
    getMyFundRequests: build.query(query((id) => walletService.getFundRequests(id), ['FundRequests'])),
    getTransfers: build.query(query((id) => walletService.getTransfers(id), ['Wallet'])),
    getTopupSummary: build.query(
      query((id) => walletService.getTopupSummary(id), ['Wallet', 'FundRequests']),
    ),
    getTopupLedger: build.query(query((id) => walletService.getTopupLedger(id), ['Wallet'])),
    getShoppingSummary: build.query(query((id) => walletService.getShoppingSummary(id), ['Wallet'])),
    getShoppingLedger: build.query(query((id) => walletService.getShoppingLedger(id), ['Wallet'])),
    getConversions: build.query(query((id) => walletService.getConversions(id), ['Wallet'])),
    convertToTopup: build.mutation(
      mutation(({ memberId, form }) => walletService.convertToTopup(memberId, form), ['Wallet']),
    ),
    getMyWithdrawals: build.query(query((id) => walletService.getWithdrawals(id), ['Withdrawals'])),
    requestFund: build.mutation(
      mutation(({ memberId, form }) => walletService.requestFund(memberId, form), ['FundRequests']),
    ),
    transfer: build.mutation(
      mutation(({ memberId, form }) => walletService.transfer(memberId, form), ['Wallet', 'Members']),
    ),
    withdraw: build.mutation(
      mutation(({ memberId, form }) => walletService.withdraw(memberId, form), ['Withdrawals', 'Wallet']),
    ),

    getActivatable: build.query(query((id) => activationService.getActivatable(id), ['Members'])),
    getMyActivations: build.query(query((id) => activationService.getMyActivations(id), ['Activations'])),
    activateId: build.mutation(
      mutation(
        ({ memberId, form }) => activationService.activate(memberId, form),
        ['Activations', 'Members', 'Wallet'],
      ),
    ),

    getMyOrders: build.query(query((id) => shopService.getOrders(id), ['Orders'])),
    placeOrder: build.mutation(
      mutation((order) => shopService.placeOrder(order), ['Orders', 'Wallet', 'Products', 'Members']),
    ),
    verifyPayment: build.mutation(
      mutation((payment) => shopService.verifyPayment(payment), ['Orders', 'Wallet', 'Products', 'Members']),
    ),

    getMyTickets: build.query(query((id) => supportService.getTickets(id), ['Tickets'])),
    createTicket: build.mutation(
      mutation(({ memberId, ticket }) => supportService.createTicket(memberId, ticket), ['Tickets']),
    ),

    // ---------- admin ----------
    getAdminDashboard: build.query(query(() => adminService.getDashboard(), TAGS)),

    getMembers: build.query(query(() => adminService.getMembers(), ['Members'])),
    getMember: build.query(query((id) => adminService.getMember(id), ['Members'])),
    createMember: build.mutation(
      mutation(({ profile, login }) => adminService.createMember(profile, login), ['Members']),
    ),
    updateMember: build.mutation(
      mutation(({ id, changes }) => adminService.updateMember(id, changes), ['Members']),
    ),
    resetPassword: build.mutation(
      mutation(({ id, login }) => adminService.resetPassword(id, login), ['Members']),
    ),
    setRestrictions: build.mutation(
      mutation(
        ({ id, restrictions }) => adminService.setRestrictions(id, restrictions),
        ['Members', 'Incomes'],
      ),
    ),
    setMemberStatus: build.mutation(
      mutation(({ id, status }) => adminService.setMemberStatus(id, status), ['Members']),
    ),

    getJoinRequests: build.query(query(() => adminService.getJoinRequests(), ['JoinRequests'])),
    approveJoinRequest: build.mutation(
      mutation(({ id, login }) => adminService.approveJoinRequest(id, login), ['JoinRequests', 'Members']),
    ),
    rejectJoinRequest: build.mutation(
      mutation(({ id, remark }) => adminService.rejectJoinRequest(id, remark), ['JoinRequests']),
    ),

    getKycRequests: build.query(query(() => adminService.getKycRequests(), ['Members'])),
    reviewKyc: build.mutation(
      mutation(({ id, ...decision }) => adminService.reviewKyc(id, decision), ['Members']),
    ),

    getWithdrawals: build.query(query(() => adminService.getWithdrawals(), ['Withdrawals'])),
    reviewWithdrawal: build.mutation(
      mutation(({ id, ...review }) => adminService.reviewWithdrawal(id, review), ['Withdrawals', 'Wallet']),
    ),
    getFundRequests: build.query(query(() => adminService.getFundRequests(), ['FundRequests'])),
    reviewFundRequest: build.mutation(
      mutation(
        ({ id, status, remark }) => adminService.reviewFundRequest(id, status, remark),
        ['FundRequests', 'Wallet'],
      ),
    ),

    getOrders: build.query(query(() => adminService.getOrders(), ['Orders'])),
    updateOrderStatus: build.mutation(
      mutation(({ id, status }) => adminService.updateOrderStatus(id, status), ['Orders', 'Wallet']),
    ),
    getAdminProducts: build.query(query(() => adminService.getProducts(), ['Products'])),
    saveProduct: build.mutation(mutation((product) => adminService.saveProduct(product), ['Products'])),
    toggleProduct: build.mutation(mutation((id) => adminService.toggleProduct(id), ['Products'])),

    getPackages: build.query(query(() => adminService.getPackages(), ['Config'])),
    savePackage: build.mutation(mutation((values) => adminService.savePackage(values), ['Config'])),

    getPayouts: build.query(query(() => adminService.getPayouts(), ['Incomes'])),
    releasePayouts: build.mutation(mutation(() => adminService.releasePayouts(), ['Incomes', 'Wallet'])),
    getAllIncomes: build.query(query(() => adminService.getIncomes(), ['Incomes'])),
    getTransactions: build.query(
      query(
        () => adminService.getTransactions(),
        ['Incomes', 'FundRequests', 'Withdrawals', 'Orders', 'Activations', 'Wallet'],
      ),
    ),
    getUpcomingPayments: build.query(
      query(() => adminService.getUpcomingPayments(), ['Incomes', 'Withdrawals', 'Members']),
    ),

    getRankAchievers: build.query(query(() => adminService.getRankAchievers(), ['Members'])),
    getRewards: build.query(query(() => adminService.getRewards(), ['Rewards'])),
    deliverReward: build.mutation(
      mutation(({ id, remark }) => adminService.deliverReward(id, remark), ['Rewards']),
    ),

    getActivations: build.query(query(() => adminService.getActivations(), ['Activations'])),
    activateMember: build.mutation(
      mutation(
        ({ memberId, packageId, mode }) => adminService.activateMember(memberId, packageId, mode),
        ['Activations', 'Members'],
      ),
    ),
    updateDelivery: build.mutation(
      mutation(({ id, status }) => adminService.updateDelivery(id, status), ['Activations']),
    ),

    getMasters: build.query(query(() => adminService.getMasters(), ['Masters'])),
    saveMaster: build.mutation(
      mutation(({ kind, values }) => adminService.saveMaster(kind, values), ['Masters']),
    ),
    toggleMaster: build.mutation(
      mutation(({ kind, id }) => adminService.toggleMaster(kind, id), ['Masters']),
    ),

    getAdminTree: build.query(query(({ rootId, depth }) => adminService.getTree(rootId, depth), ['Members'])),
    getAdminLevelWise: build.query(query((id) => adminService.getLevelWise(id), ['Members'])),
    getTreeRoots: build.query(query(() => adminService.getTreeRoots(), ['Members'])),

    getTickets: build.query(query(() => adminService.getTickets(), ['Tickets'])),
    replyTicket: build.mutation(
      mutation(({ id, reply }) => adminService.replyTicket(id, reply), ['Tickets']),
    ),
    getEnquiries: build.query(query(() => adminService.getEnquiries(), ['Enquiries'])),
    replyEnquiry: build.mutation(
      mutation(({ id, reply }) => adminService.replyEnquiry(id, reply), ['Enquiries']),
    ),
  }),
});

export const {
  useGetConfigQuery,
  useGetProductsQuery,
  useGetProductQuery,
  useLookupMemberQuery,
  useGetCompanyBanksQuery,
  useSubmitJoinRequestMutation,
  useForgotPasswordMutation,
  useChangePasswordMutation,
  useSendEnquiryMutation,
  useGetProfileQuery,
  useGetMemberDashboardQuery,
  useGetRankProgressQuery,
  useUpdateProfileMutation,
  useUploadKycMutation,
  useGetTreeQuery,
  useGetDownlineQuery,
  useLazyGetDownlineQuery,
  useGetDirectQuery,
  useGetLevelWiseQuery,
  useGetIncomesQuery,
  useGetMatchingQuery,
  useGetWalletSummaryQuery,
  useGetLedgerQuery,
  useGetMyFundRequestsQuery,
  useGetTransfersQuery,
  useGetTopupSummaryQuery,
  useGetTopupLedgerQuery,
  useGetShoppingSummaryQuery,
  useGetShoppingLedgerQuery,
  useGetConversionsQuery,
  useConvertToTopupMutation,
  useGetMyWithdrawalsQuery,
  useRequestFundMutation,
  useTransferMutation,
  useWithdrawMutation,
  useGetActivatableQuery,
  useGetMyActivationsQuery,
  useActivateIdMutation,
  useGetMyOrdersQuery,
  usePlaceOrderMutation,
  useVerifyPaymentMutation,
  useGetMyTicketsQuery,
  useCreateTicketMutation,
  useGetAdminDashboardQuery,
  useGetMembersQuery,
  useGetMemberQuery,
  useCreateMemberMutation,
  useUpdateMemberMutation,
  useResetPasswordMutation,
  useSetRestrictionsMutation,
  useSetMemberStatusMutation,
  useGetJoinRequestsQuery,
  useApproveJoinRequestMutation,
  useRejectJoinRequestMutation,
  useGetKycRequestsQuery,
  useReviewKycMutation,
  useGetWithdrawalsQuery,
  useReviewWithdrawalMutation,
  useGetFundRequestsQuery,
  useReviewFundRequestMutation,
  useGetOrdersQuery,
  useUpdateOrderStatusMutation,
  useGetAdminProductsQuery,
  useSaveProductMutation,
  useToggleProductMutation,
  useGetPackagesQuery,
  useSavePackageMutation,
  useGetPayoutsQuery,
  useReleasePayoutsMutation,
  useGetAllIncomesQuery,
  useGetTransactionsQuery,
  useGetUpcomingPaymentsQuery,
  useGetRankAchieversQuery,
  useGetRewardsQuery,
  useDeliverRewardMutation,
  useGetActivationsQuery,
  useActivateMemberMutation,
  useUpdateDeliveryMutation,
  useGetMastersQuery,
  useSaveMasterMutation,
  useToggleMasterMutation,
  useGetAdminTreeQuery,
  useLazyGetAdminTreeQuery,
  useGetAdminLevelWiseQuery,
  useGetTreeRootsQuery,
  useGetTicketsQuery,
  useReplyTicketMutation,
  useGetEnquiriesQuery,
  useReplyEnquiryMutation,
} = api;

// Maps an RTK Query hook result to the { data, loading, error, reload } shape the pages use.
// `data` belongs to the current arguments only, so changing them (another member's tree) shows a loader
// instead of the previous member's data; a plain refetch keeps the old data on screen.
export const queryState = ({ currentData, error, isLoading, isFetching, refetch }) => ({
  data: currentData,
  loading: isLoading || (isFetching && currentData === undefined),
  error: currentData === undefined ? (error ?? null) : null,
  reload: refetch,
});
